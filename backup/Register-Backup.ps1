param(
    [Parameter(Mandatory)][string]$Destination,
    [Parameter(Mandatory)][string]$PassFile,
    [int]$Port = 55471,
    [string]$PgBin = "$env:ProgramFiles\PostgreSQL\18\bin",
    [datetime]$Time = '02:00'
)
$ErrorActionPreference = 'Stop'
$name = 'PM11-Monitor-Backup'
$script = (Resolve-Path -LiteralPath "$PSScriptRoot\Backup.ps1").ProviderPath
$pass = (Resolve-Path -LiteralPath $PassFile).ProviderPath
$tools = (Resolve-Path -LiteralPath $PgBin).ProviderPath
$folder = [IO.Directory]::CreateDirectory($ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Destination)).FullName
$user = [Security.Principal.WindowsIdentity]::GetCurrent().Name
$command = '-NoProfile -NonInteractive -WindowStyle Hidden -File "{0}" -Destination "{1}" -PassFile "{2}" -Port {3} -PgBin "{4}"' -f $script, $folder, $pass, $Port, $tools
$action = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe" -Argument $command
$trigger = New-ScheduledTaskTrigger -Daily -At $Time
$account = New-ScheduledTaskPrincipal -UserId $user -LogonType Interactive -RunLevel Limited
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Hours 1)
Register-ScheduledTask -TaskName $name -Action $action -Trigger $trigger -Settings $settings -Principal $account
