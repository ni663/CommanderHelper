<#
.SYNOPSIS
    Small HTTP proxy that lets the Commander Helper phone app ask Claude about plays
    without the Anthropic API key ever living on the phone.

.DESCRIPTION
    Runs on the home Windows Server 2019 box. The phone reaches it over Tailscale.
    Endpoints:
        GET  /health   -> {"status":"ok","model":"..."}
        POST /ask      -> body {"question":"...","board":"..."}  returns {"answer":"..."}
    Every request must carry the shared token in the X-Proxy-Token header.

    First run (elevated PowerShell):
        .\CommanderAiProxy.ps1 -Setup
    That stores the API key (DPAPI, machine scope, file locked to SYSTEM and Administrators),
    generates the phone token, opens the firewall to Tailscale addresses only, and registers
    a startup scheduled task that runs the proxy as SYSTEM.

    Run in the foreground for testing (elevated):
        .\CommanderAiProxy.ps1

.PARAMETER Setup
    Interactive setup: API key, token, config, firewall rule, scheduled task.

.PARAMETER NewToken
    With -Setup, generate a new phone token even if one already exists.

.PARAMETER ShowToken
    Print the current phone token and exit.
#>
[CmdletBinding()]
param(
    [switch]$Setup,
    [switch]$NewToken,
    [switch]$ShowToken
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
Add-Type -AssemblyName System.Security

$ConfigPath = Join-Path -Path $PSScriptRoot -ChildPath 'config.json'
$KeyPath    = Join-Path -Path $PSScriptRoot -ChildPath 'anthropic.key'
$LogPath    = Join-Path -Path $PSScriptRoot -ChildPath 'proxy.log'
$TaskName   = 'CommanderAiProxy'

$DefaultConfig = [ordered]@{
    Port               = 8787
    Token              = ''
    Model              = 'claude-sonnet-5-5'
    MaxTokens          = 1500
    MaxRequestsPerHour = 60
    MaxBodyBytes       = 200000
}

$SystemPrompt = @'
You are a Magic: The Gathering rules expert and Commander (EDH) strategy helper, answering on a phone during a paper game.

The user message contains a snapshot of the board followed by a question. The ORACLE TEXT section is authoritative for what cards do. Current power/toughness values already include counters, temporary effects, and the listed anthem bonus.

How to answer:
- Lead with the direct answer in one or two sentences.
- Then walk through what happens step by step: casting, triggers (in the order they go on the stack and which player controls them), any choices the player must make, and the final result including updated counters and power/toughness.
- Cite comprehensive rule numbers when a ruling hinges on one (for example 704.5q or 603.3b).
- If the board snapshot is missing something you need (an opponent's board, cards in hand, mana available), say what you assumed.
- If an interaction is genuinely ambiguous or depends on layers or replacement effects, say so plainly instead of guessing.
- Plain text only: no markdown tables, no headings, short paragraphs or simple numbered steps. Do not use em dashes.
- Keep it under about 250 words unless the interaction truly needs more.
'@

function Write-ProxyLog {
    param([string]$Message)
    $line = '{0}  {1}' -f (Get-Date -Format 'yyyy-MM-dd HH:mm:ss'), $Message
    Add-Content -Path $LogPath -Value $line -Encoding UTF8
    Write-Verbose -Message $line
}

function Get-ProxyConfig {
    $config = [ordered]@{}
    foreach ($key in $DefaultConfig.Keys) { $config[$key] = $DefaultConfig[$key] }
    if (Test-Path -Path $ConfigPath) {
        $saved = Get-Content -Path $ConfigPath -Raw -Encoding UTF8 | ConvertFrom-Json
        foreach ($property in $saved.PSObject.Properties) { $config[$property.Name] = $property.Value }
    }
    return $config
}

function Save-ProxyConfig {
    param($Config)
    $Config | ConvertTo-Json | Set-Content -Path $ConfigPath -Encoding UTF8
}

function Get-RandomProxyToken {
    $bytes = New-Object -TypeName byte[] -ArgumentList 32
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

function Protect-ApiKey {
    param([Security.SecureString]$SecureKey)
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($SecureKey)
    try {
        $plain = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr)
    }
    finally {
        [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
    $protected = [Security.Cryptography.ProtectedData]::Protect(
        [Text.Encoding]::UTF8.GetBytes($plain), $null,
        [Security.Cryptography.DataProtectionScope]::LocalMachine)
    [IO.File]::WriteAllBytes($KeyPath, $protected)

    # Lock the key file to SYSTEM and Administrators only.
    $acl = New-Object -TypeName System.Security.AccessControl.FileSecurity
    $acl.SetAccessRuleProtection($true, $false)
    foreach ($identity in @('NT AUTHORITY\SYSTEM', 'BUILTIN\Administrators')) {
        $rule = New-Object -TypeName System.Security.AccessControl.FileSystemAccessRule -ArgumentList $identity, 'FullControl', 'Allow'
        $acl.AddAccessRule($rule)
    }
    Set-Acl -Path $KeyPath -AclObject $acl
}

function Get-ApiKey {
    if (-not (Test-Path -Path $KeyPath)) { throw "No API key stored. Run: .\CommanderAiProxy.ps1 -Setup" }
    $protected = [IO.File]::ReadAllBytes($KeyPath)
    $bytes = [Security.Cryptography.ProtectedData]::Unprotect(
        $protected, $null, [Security.Cryptography.DataProtectionScope]::LocalMachine)
    return [Text.Encoding]::UTF8.GetString($bytes)
}

function Test-IsAdministrator {
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent()
    $principal = New-Object -TypeName Security.Principal.WindowsPrincipal -ArgumentList $identity
    return $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
}

function Invoke-ProxySetup {
    param([switch]$RotateToken)

    if (-not (Test-IsAdministrator)) { throw 'Run -Setup from an elevated PowerShell window.' }

    $config = Get-ProxyConfig

    $secure = Read-Host -Prompt 'Paste your Anthropic API key (input hidden)' -AsSecureString
    if ($secure.Length -lt 20) { throw 'That does not look like an API key.' }
    Protect-ApiKey -SecureKey $secure
    Write-Output -InputObject "API key stored (encrypted) at $KeyPath"

    if ($RotateToken -or [string]::IsNullOrWhiteSpace([string]$config['Token'])) {
        $config['Token'] = Get-RandomProxyToken
        Write-Output -InputObject 'Generated a new phone token.'
    }
    Save-ProxyConfig -Config $config

    $port = [int]$config['Port']
    $ruleName = "Commander AI Proxy (Tailscale only, TCP ${port})"
    Get-NetFirewallRule -DisplayName 'Commander AI Proxy*' -ErrorAction SilentlyContinue | Remove-NetFirewallRule
    New-NetFirewallRule -DisplayName $ruleName -Direction Inbound -Protocol TCP -LocalPort $port `
        -RemoteAddress '100.64.0.0/10' -Action Allow -Profile Any | Out-Null
    Write-Output -InputObject "Firewall: inbound TCP ${port} allowed from Tailscale range 100.64.0.0/10 only."

    $scriptPath = $PSCommandPath
    $action = New-ScheduledTaskAction -Execute 'powershell.exe' `
        -Argument "-NoProfile -ExecutionPolicy Bypass -File `"$scriptPath`""
    $trigger = New-ScheduledTaskTrigger -AtStartup
    $principal = New-ScheduledTaskPrincipal -UserId 'SYSTEM' -LogonType ServiceAccount -RunLevel Highest
    $settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries `
        -ExecutionTimeLimit ([TimeSpan]::Zero) -RestartCount 5 -RestartInterval (New-TimeSpan -Minutes 1)
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Principal $principal `
        -Settings $settings -Force | Out-Null
    Stop-ScheduledTask -TaskName $TaskName -ErrorAction SilentlyContinue
    Start-ScheduledTask -TaskName $TaskName
    Write-Output -InputObject "Scheduled task '$TaskName' registered (runs as SYSTEM at startup) and started."

    Write-Output -InputObject ''
    Write-Output -InputObject 'Enter these in the phone app under Settings:'
    Write-Output -InputObject "  Proxy URL:   http://<this server's Tailscale IP>:${port}"
    Write-Output -InputObject "  Proxy token: $($config['Token'])"
    Write-Output -InputObject ''
    Write-Output -InputObject 'Find the Tailscale IP with: tailscale ip -4'
}

function Read-ErrorResponseBody {
    param($ErrorRecord)
    try {
        $response = $ErrorRecord.Exception.Response
        if ($null -eq $response) { return $ErrorRecord.Exception.Message }
        $reader = New-Object -TypeName IO.StreamReader -ArgumentList $response.GetResponseStream(), ([Text.Encoding]::UTF8)
        try { return $reader.ReadToEnd() } finally { $reader.Dispose() }
    }
    catch {
        return $ErrorRecord.Exception.Message
    }
}

function Invoke-Claude {
    param(
        [string]$ApiKey,
        $Config,
        [string]$Question,
        [string]$Board
    )
    $userText = "BOARD SNAPSHOT`n$Board`n`nQUESTION`n$Question"
    $body = [ordered]@{
        model      = [string]$Config['Model']
        max_tokens = [int]$Config['MaxTokens']
        system     = $SystemPrompt
        messages   = @(
            [ordered]@{ role = 'user'; content = $userText }
        )
    }
    $json = $body | ConvertTo-Json -Depth 10
    $headers = @{
        'x-api-key'         = $ApiKey
        'anthropic-version' = '2023-06-01'
    }

    try {
        $response = Invoke-WebRequest -Uri 'https://api.anthropic.com/v1/messages' -Method Post -Headers $headers `
            -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($json)) `
            -UseBasicParsing -TimeoutSec 120
    }
    catch {
        $detail = Read-ErrorResponseBody -ErrorRecord $_
        throw "Anthropic API error: $detail"
    }

    $raw = [Text.Encoding]::UTF8.GetString($response.RawContentStream.ToArray())
    $result = $raw | ConvertFrom-Json
    $answer = ($result.content | Where-Object -FilterScript { $_.type -eq 'text' } | ForEach-Object -Process { $_.text }) -join "`n"
    $usage = 'in={0} out={1}' -f $result.usage.input_tokens, $result.usage.output_tokens
    return [pscustomobject]@{ Answer = $answer; Usage = $usage }
}

function Send-JsonResponse {
    param(
        [System.Net.HttpListenerResponse]$Response,
        [int]$StatusCode,
        $Object
    )
    try {
        $json = $Object | ConvertTo-Json -Depth 5 -Compress
        $bytes = [Text.Encoding]::UTF8.GetBytes($json)
        $Response.StatusCode = $StatusCode
        $Response.ContentType = 'application/json; charset=utf-8'
        $Response.ContentLength64 = $bytes.Length
        $Response.OutputStream.Write($bytes, 0, $bytes.Length)
    }
    finally {
        $Response.OutputStream.Close()
    }
}

function Invoke-ProxyServer {
    $config = Get-ProxyConfig
    if ([string]::IsNullOrWhiteSpace([string]$config['Token'])) { throw 'No token configured. Run -Setup first.' }
    $apiKey = Get-ApiKey
    $token = [string]$config['Token']
    $port = [int]$config['Port']
    $maxPerHour = [int]$config['MaxRequestsPerHour']
    $maxBody = [int]$config['MaxBodyBytes']
    $recent = New-Object -TypeName 'System.Collections.Generic.List[datetime]'

    $listener = New-Object -TypeName System.Net.HttpListener
    $listener.Prefixes.Add("http://+:${port}/")
    $listener.Start()
    Write-ProxyLog -Message "Proxy listening on port ${port}, model $($config['Model'])"

    try {
        while ($listener.IsListening) {
            $context = $listener.GetContext()
            $request = $context.Request
            $response = $context.Response
            $path = $request.Url.AbsolutePath.TrimEnd('/').ToLowerInvariant()
            $remote = $request.RemoteEndPoint.Address.ToString()

            try {
                if ($request.Headers['X-Proxy-Token'] -cne $token) {
                    Write-ProxyLog -Message "401 $($request.HttpMethod) $path from $remote"
                    Send-JsonResponse -Response $response -StatusCode 401 -Object @{ error = 'Bad or missing token.' }
                    continue
                }

                if ($request.HttpMethod -eq 'GET' -and $path -eq '/health') {
                    Send-JsonResponse -Response $response -StatusCode 200 -Object @{ status = 'ok'; model = [string]$config['Model'] }
                    continue
                }

                if ($request.HttpMethod -eq 'POST' -and $path -eq '/ask') {
                    $cutoff = (Get-Date).AddHours(-1)
                    $kept = @($recent | Where-Object -FilterScript { $_ -ge $cutoff })
                    $recent.Clear()
                    foreach ($stamp in $kept) { $recent.Add($stamp) }
                    if ($recent.Count -ge $maxPerHour) {
                        Write-ProxyLog -Message "429 rate limit from $remote"
                        Send-JsonResponse -Response $response -StatusCode 429 -Object @{ error = "Hourly limit of $maxPerHour questions reached." }
                        continue
                    }
                    if ($request.ContentLength64 -gt $maxBody) {
                        Send-JsonResponse -Response $response -StatusCode 413 -Object @{ error = 'Request too large.' }
                        continue
                    }

                    $reader = New-Object -TypeName IO.StreamReader -ArgumentList $request.InputStream, ([Text.Encoding]::UTF8)
                    try { $rawBody = $reader.ReadToEnd() } finally { $reader.Dispose() }
                    $payload = $rawBody | ConvertFrom-Json
                    $question = if ($payload.PSObject.Properties['question']) { [string]$payload.question } else { '' }
                    $board = if ($payload.PSObject.Properties['board']) { [string]$payload.board } else { '' }
                    if ([string]::IsNullOrWhiteSpace($question)) {
                        Send-JsonResponse -Response $response -StatusCode 400 -Object @{ error = 'Question is empty.' }
                        continue
                    }

                    $recent.Add((Get-Date))
                    $result = Invoke-Claude -ApiKey $apiKey -Config $config -Question $question -Board $board
                    Write-ProxyLog -Message "200 /ask from $remote ($($result.Usage))"
                    Send-JsonResponse -Response $response -StatusCode 200 -Object @{ answer = $result.Answer }
                    continue
                }

                Send-JsonResponse -Response $response -StatusCode 404 -Object @{ error = 'Not found.' }
            }
            catch {
                $message = $_.Exception.Message
                Write-ProxyLog -Message "500 $path from ${remote}: $message"
                try { Send-JsonResponse -Response $response -StatusCode 500 -Object @{ error = $message } }
                catch { Write-ProxyLog -Message "Could not send error response: $($_.Exception.Message)" }
            }
        }
    }
    finally {
        $listener.Stop()
        $listener.Close()
        Write-ProxyLog -Message 'Proxy stopped'
    }
}

if ($ShowToken) {
    $config = Get-ProxyConfig
    Write-Output -InputObject $config['Token']
    return
}

if ($Setup) {
    Invoke-ProxySetup -RotateToken:$NewToken
    return
}

Invoke-ProxyServer
