# Allows inbound SSH on all network profiles (fixes timeout when Wi-Fi is classified as Public).
# Must be run as Administrator.
$log = "$PSScriptRoot\fix-ssh-firewall.log"
function Log($msg) { "$([DateTime]::Now.ToString('HH:mm:ss')) $msg" | Tee-Object -FilePath $log -Append }

try {
    $rule = Get-NetFirewallRule -DisplayName 'OpenSSH SSH Server (sshd)' -ErrorAction SilentlyContinue
    if ($rule) {
        Set-NetFirewallRule -DisplayName 'OpenSSH SSH Server (sshd)' -Profile Any -Enabled True -Action Allow
        Log "Updated existing OpenSSH rule to apply to all profiles"
    } else {
        New-NetFirewallRule -Name 'OpenSSH-Server-In-TCP' -DisplayName 'OpenSSH SSH Server (sshd)' -Enabled True -Direction Inbound -Protocol TCP -Action Allow -LocalPort 22 | Out-Null
        Log "Created new firewall rule for port 22 (all profiles)"
    }
    Get-NetFirewallRule -DisplayName 'OpenSSH SSH Server (sshd)' | Select-Object DisplayName, Enabled, Direction, Action, Profile | Format-List | Out-String | ForEach-Object { Log $_ }
    Log "DONE"
} catch {
    Log "ERROR: $_"
    exit 1
}
