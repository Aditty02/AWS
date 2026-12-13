# Installs and configures OpenSSH Server on Windows so this PC can be used remotely over SSH.
# Must be run as Administrator.
$log = "$PSScriptRoot\install-ssh.log"
function Log($msg) { "$([DateTime]::Now.ToString('HH:mm:ss')) $msg" | Tee-Object -FilePath $log -Append }

try {
    Log "Starting OpenSSH Server setup"

    $cap = Get-WindowsCapability -Online -Name OpenSSH.Server~~~~0.0.1.0
    if ($cap.State -ne 'Installed') {
        Log "Installing OpenSSH.Server capability (this can take a minute)..."
        Add-WindowsCapability -Online -Name OpenSSH.Server~~~~0.0.1.0 | Out-Null
    } else {
        Log "OpenSSH.Server already installed"
    }

    Set-Service -Name sshd -StartupType Automatic
    Start-Service sshd
    Log "sshd service: $((Get-Service sshd).Status), startup: Automatic"

    # Ensure firewall allows inbound SSH on port 22
    $rule = Get-NetFirewallRule -Name 'OpenSSH-Server-In-TCP' -ErrorAction SilentlyContinue
    if (-not $rule) {
        New-NetFirewallRule -Name 'OpenSSH-Server-In-TCP' -DisplayName 'OpenSSH Server (sshd)' -Enabled True -Direction Inbound -Protocol TCP -Action Allow -LocalPort 22 | Out-Null
        Log "Created firewall rule for port 22"
    } else {
        Enable-NetFirewallRule -Name 'OpenSSH-Server-In-TCP'
        Log "Firewall rule already exists, enabled"
    }

    # Set default shell for SSH sessions to PowerShell
    $ps = "$env:SystemRoot\System32\WindowsPowerShell\v1.0\powershell.exe"
    New-ItemProperty -Path 'HKLM:\SOFTWARE\OpenSSH' -Name DefaultShell -Value $ps -PropertyType String -Force | Out-Null
    Log "Default SSH shell set to PowerShell"

    Log "DONE - SSH server is running on port 22"
} catch {
    Log "ERROR: $_"
    exit 1
}
