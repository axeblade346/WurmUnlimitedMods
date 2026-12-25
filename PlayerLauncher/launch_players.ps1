# Player Launcher 1.0.0 by Axeblade (axeblade346). MIT licence.
# Launch_Players: starts every player in Launch_Players.txt, one after the other, each with its own mods.
# Started by Launch_Players.bat (which sits in the WurmLauncher folder, next to WurmLauncher.exe).
# LaunchConfig.ini holds a player only while that player's game starts; it is put back after each one.
# Launch_Players_Recover.bat (-Recover) tidies up after a run that was cut off (window closed, PC restarted ...):
# it can start the players that were not started yet, or remove what the run left behind.
# Launch_Players_Setup.bat (-Setup) makes Launch_Players.txt: it asks which of your characters to start, and on which server.
param([switch]$Recover, [switch]$Setup)
$ErrorActionPreference = 'Stop'
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $here

$exe   = Join-Path $here 'WurmLauncher.exe'
$ini   = Join-Path $here 'LaunchConfig.ini'
$iniBk = Join-Path $here 'LaunchConfig.ini.launchplayers'
$list  = Join-Path $here 'Launch_Players.txt'
$mods  = Join-Path $here 'mods'
$profD = Join-Path $mods 'modprofiles\players'
$state = Join-Path $mods 'modprofiles\state.properties'
$stBk  = "$state.launchplayers"
$runF  = Join-Path $mods 'modprofiles\launch_run.txt'               # only there while a run is going: who is started
$startF = Join-Path $mods 'modprofiles\launch_start.properties'     # only there while a run is going: mods before it
$nextF = Join-Path $mods 'modprofiles\next_player.txt'

function Say($t) { Write-Host ('[{0}] {1}' -f (Get-Date -Format 'HH:mm:ss'), $t) }

if (-not (Test-Path $exe)) { Say "WurmLauncher.exe not found here ($here). Put Launch_Players.bat in the WurmLauncher folder."; exit 1 }
if (-not (Test-Path $ini) -and -not (Test-Path $iniBk)) { Say 'LaunchConfig.ini not found. Start WurmLauncher.exe once by itself, then try again.'; exit 1 }
if (-not (Test-Path (Join-Path $mods 'modprofiles.properties'))) {
    Say 'The Mod Profiles mod is not installed or is switched off (mods\modprofiles.properties). It does the logging in, so it is needed:'
    Write-Host '   Mod Profiles:         https://github.com/axeblade346/WurmUnlimitedMods/tree/main/ModProfiles'
    Write-Host '   Mod Manager by Spike: https://sklotopolis.freeforums.net/thread/8221/mod-manager   (install this one first)'
    exit 1
}
if (-not (Test-Path (Join-Path $mods 'ModManagerMod.properties'))) {
    Say 'Mod Manager by Spike is not installed or is switched off (mods\ModManagerMod.properties). Mod Profiles 2.0 and newer need it:'
    Write-Host '   https://sklotopolis.freeforums.net/thread/8221/mod-manager'
    exit 1
}

# ---------------------------------------------------------------- setup: which players, which server
$playersMark = '# Players (remove the # in front of a player to start it):'
function New-List {                                   # the same file as Mod Profiles makes
    return @(
        '# Players for Launch_Players.bat - one per line:',
        '#     player ; server ; port ; server password',
        '# Server, port and password are optional on a player line: if left out, the "server =" and',
        '# "port =" lines below are used (port 3724 if there is no "port =" line either).',
        '# Lines starting with # are skipped. Mod Profiles adds new players (with a # in front) when the',
        '# game starts, so the list below always has every player in WurmLauncher\PlayerFiles.',
        '#',
        "# The launcher's server list shows each server as  address:port - name  (with Mod Profiles).",
        '#',
        '# Seconds to wait before the next player starts (each game has to finish loading its mods first).',
        '# first_wait is after the first player (mods such as SkloGraphics may update themselves then),',
        '# wait is after each of the others:',
        'first_wait = 60',
        'wait = 40',
        '#',
        '# Server and port used when a player line has none. Remove the # in front of a block to use it.',
        '# server = ',
        '# port = 3724',
        '#',
        $playersMark)
}
function Get-LineName($line) { return ($line.Trim() -replace '^[#\s]+', '').Split(';')[0].Trim() }
function Test-LineOn($line) { return -not $line.Trim().StartsWith('#') }
# "key = value" in the lines; an empty value puts a # in front of the line
function Set-ListValue($lines, $key, $value) {
    $at = -1
    for ($n = 0; $n -lt $lines.Count; $n++) { if ($lines[$n] -match "^\s*$key\s*=") { $at = $n; break } }
    if ($at -lt 0) { for ($n = 0; $n -lt $lines.Count; $n++) { if ($lines[$n] -match "^\s*#\s*$key\s*=") { $at = $n; break } } }
    if (-not $value) { if ($at -ge 0 -and (Test-LineOn $lines[$at])) { $lines[$at] = "# $($lines[$at].Trim())" }; return $lines }
    if ($at -ge 0) { $lines[$at] = "$key = $value"; return $lines }
    return @("$key = $value") + $lines
}
function Invoke-Setup {                               # $true when Launch_Players.txt was saved
    $dir = Join-Path $here 'PlayerFiles\players'
    $chars = @()
    if (Test-Path $dir) { $chars = @(Get-ChildItem $dir -Directory | ForEach-Object { $_.Name } | Sort-Object) }
    if (-not $chars) { Say 'No characters found in PlayerFiles\players. Log in once with each character, then run this again.'; return $false }
    $lines = @($(if (Test-Path $list) { [IO.File]::ReadAllLines($list) } else { New-List }))
    $server = ''; $port = '3724'
    foreach ($l in $lines) {
        if ($l -match '^\s*server\s*=\s*(.*)$') { $server = $Matches[1].Trim() }
        elseif ($l -match '^\s*port\s*=\s*(\d+)') { $port = $Matches[1] }
    }
    $on = @($chars | Where-Object { $c = $_; @($lines | Where-Object { (Test-LineOn $_) -and (Get-LineName $_) -eq $c }).Count })

    Write-Host ''
    Say 'Characters on this PC (* = started by Launch_Players.bat now):'
    for ($n = 0; $n -lt $chars.Count; $n++) { Write-Host ('  {0} {1,3}  {2}' -f $(if ($on -contains $chars[$n]) { '*' } else { ' ' }), ($n + 1), $chars[$n]) }
    Write-Host ''
    while ($true) {
        $a = "$(Read-Host 'Numbers of the characters to start, such as 1 3 4 (A = all, Q = quit, Enter = keep the ones with a *)')".Trim()
        if ($a -eq 'Q') { return $false }
        if ($a -eq 'A') { $on = $chars; break }
        if ($a -eq '') { if ($on) { break }; Write-Host '   Pick at least one.'; continue }
        $nums = @($a -split '[,;\s]+' | Where-Object { $_ })
        $bad = @($nums | Where-Object { $_ -notmatch '^\d{1,4}$' -or [int]$_ -lt 1 -or [int]$_ -gt $chars.Count })
        if ($bad) { Write-Host "   Not in the list: $($bad -join ', ')"; continue }
        $on = @($nums | ForEach-Object { $chars[[int]$_ - 1] } | Select-Object -Unique)
        break
    }

    Write-Host ''
    Write-Host 'Server to connect to, as address or address:port. The launcher shows it in front of each server name.'
    Write-Host '   S = Sklotopolis (176.9.149.249:3724)     N = none: you pick the server and press Connect yourself'
    while ($true) {
        $a = "$(Read-Host $(if ($server) { "Server (Enter = keep ${server}:$port)" } else { 'Server (Enter = none)' }))".Trim()
        if ($a -eq '') { break }
        if ($a -eq 'N') { $server = ''; break }
        if ($a -eq 'S') { $server = '176.9.149.249'; $port = '3724'; break }
        if ($a -match '^([A-Za-z0-9.-]+)(?::(\d{1,5}))?$' -and $Matches[1].Contains('.') -or $a -match '^(localhost)(?::(\d{1,5}))?$') {
            $server = $Matches[1]; $port = $(if ($Matches[2]) { $Matches[2] } else { '3724' }); break
        }
        Write-Host '   That is not an address. Example: 192.0.2.10:3724'
    }

    # switch the lines on or off; everything else in the file stays as it is
    foreach ($c in $chars) {
        $mine = @(for ($n = 0; $n -lt $lines.Count; $n++) { if ((Get-LineName $lines[$n]) -eq $c) { $n } })
        $want = $on -contains $c
        if ($mine.Count -eq 0) { $lines += $(if ($want) { $c } else { "# $c" }); continue }
        $active = @($mine | Where-Object { Test-LineOn $lines[$_] })
        if ($want -and $active.Count -eq 0) { $lines[$mine[0]] = $lines[$mine[0]].Trim() -replace '^[#\s]+', '' }
        if (-not $want) { foreach ($n in $active) { $lines[$n] = "# $($lines[$n].Trim())" } }
    }
    $lines = @(Set-ListValue $lines 'server' $server)
    if ($server) { $lines = @(Set-ListValue $lines 'port' $port) }
    if (Test-Path $list) { Copy-Item $list "$list.bak" -Force }
    [IO.File]::WriteAllText($list, (($lines -join "`r`n") + "`r`n"), (New-Object Text.UTF8Encoding($false)))
    Write-Host ''
    Say "Saved in Launch_Players.txt: $($on -join ', ')$(if ($server) { " -> ${server}:$port" })"
    Write-Host '   For another server or a server password per character, and for the waiting times, see the notes in that file.'
    return $true
}
if ($Setup) {
    if (Invoke-Setup) { Say 'Double-click Launch_Players.bat to start them.' } else { Say 'Nothing changed.' }
    exit 0
}

# ---------------------------------------------------------------- the list
function Read-List {
    $script:wait = 40; $script:firstWait = 60; $script:defServer = ''; $script:defPort = '3724'; $script:players = @()
    if (-not (Test-Path $list)) { return }
    foreach ($raw in [IO.File]::ReadAllLines($list)) {
        $l = $raw.Trim()
        if ($l -eq '' -or $l.StartsWith('#')) { continue }
        if ($l -match '^first_wait\s*=\s*(\d+)') { $script:firstWait = [int]$Matches[1]; continue }
        if ($l -match '^wait\s*=\s*(\d+)') { $script:wait = [int]$Matches[1]; continue }
        if ($l -match '^server\s*=\s*(.*)$') { $script:defServer = $Matches[1].Trim(); continue }
        if ($l -match '^port\s*=\s*(\d+)') { $script:defPort = $Matches[1]; continue }
        $p = @($l.Split(';') | ForEach-Object { $_.Trim() })
        $script:players += [pscustomobject]@{ Name = $p[0]; Server = $(if ($p.Count -gt 1 -and $p[1]) { $p[1] } else { '' });
                                              Port = $(if ($p.Count -gt 2 -and $p[2]) { $p[2] } else { '' }); Password = $(if ($p.Count -gt 3) { $p[3] } else { '' }) }
    }
    foreach ($p in $script:players) { if (-not $p.Server) { $p.Server = $script:defServer }; if (-not $p.Port) { $p.Port = $script:defPort } }
}
Read-List
if (-not $players -and -not $Recover) {
    Say 'No characters are picked yet, so this is the first-time setup.'
    if (-not (Invoke-Setup)) { exit 1 }
    Read-List
    Write-Host ''
    if ("$(Read-Host 'Start them now? (Y/N)')".Trim() -ne 'Y') { exit 0 }
}

# ---------------------------------------------------------------- mod files
function Get-Mods {
    $m = @{}
    Get-ChildItem $mods -File | ForEach-Object {
        if ($_.Name -like '*.properties') { $m[$_.Name.Substring(0, $_.Name.Length - 11)] = $true }
        elseif ($_.Name -like '*.properties_disabled') { $n = $_.Name.Substring(0, $_.Name.Length - 20); if (-not $m.ContainsKey($n)) { $m[$n] = $false } }
    }
    return $m
}
function Set-Mods($want) {
    $now = Get-Mods
    foreach ($k in @($now.Keys)) {
        if ($k -eq 'modprofiles' -or $k -eq 'ModManagerMod' -or -not $want.ContainsKey($k) -or $want[$k] -eq $now[$k]) { continue }
        $on = Join-Path $mods "$k.properties"; $off = Join-Path $mods "$k.properties_disabled"
        if ($want[$k]) { if (-not (Test-Path $on)) { Rename-Item $off "$k.properties" } }
        else { if (-not (Test-Path $off)) { Rename-Item $on "$k.properties_disabled" } }
    }
}
function Read-Profile($name) {
    $f = Join-Path $profD (($name -replace '[^A-Za-z0-9_-]', '_') + '.properties')
    if (-not (Test-Path $f)) { return $null }
    $m = @{}
    foreach ($l in Get-Content $f) { if ($l -match '^\s*([^#!=][^=]*?)\s*=\s*(true|false)\s*$') { $m[$Matches[1]] = ($Matches[2] -eq 'true') } }
    return $m
}
function Write-State($name, $m) {
    $lines = @('# Mod Profiles: the mod files as last seen', "@player=$name")
    foreach ($k in ($m.Keys | Sort-Object)) { $lines += "$k=$($m[$k].ToString().ToLower())" }
    New-Item -ItemType Directory -Force (Split-Path $state) | Out-Null
    Set-Content -Path $state -Value $lines -Encoding ASCII
}

# ---------------------------------------------------------------- mod settings kept per player (Mod Profiles)
# Only for mods that are installed: without mods\skloGraphics.properties (or _disabled) nothing here is done.
$settingMods = @('skloGraphics')
$setState = Join-Path $mods 'modprofiles\settings_state.properties'
$setStBk  = "$setState.launchplayers"
function Get-ModFile($mod) {
    $on = Join-Path $mods "$mod.properties"; $off = Join-Path $mods "$mod.properties_disabled"
    if (Test-Path $on) { return $on } elseif (Test-Path $off) { return $off } else { return $null }
}
function Get-Sha($f) { return (Get-FileHash -Algorithm SHA256 -Path $f).Hash.ToLower() }
function Get-SetState($mod) {
    if (-not (Test-Path $setState)) { return $null }
    foreach ($l in Get-Content $setState) { if ($l -match "^$mod\s*=\s*([0-9a-fA-F]+)") { return $Matches[1].ToLower() } }
    return $null
}
function Set-SetState($mod, $hash) {
    $lines = @()
    if (Test-Path $setState) { $lines = @(Get-Content $setState | Where-Object { $_ -notmatch "^$mod\s*=" }) }
    $lines += "$mod=$hash"
    Set-Content -Path $setState -Value $lines -Encoding ASCII
}
# $false when a mod's settings changed (an update) and nobody has checked them yet
function Test-Settings {
    foreach ($mod in $settingMods) {
        $f = Get-ModFile $mod
        if (-not $f) { continue }                       # mod not installed: nothing to check
        $note = Join-Path $mods "modprofiles\$($mod)_update.txt"
        if (Test-Path $note) {
            Say "STOP: $mod's settings changed (probably a $mod update):"
            Get-Content $note | ForEach-Object { Write-Host "   $_" }
            Say "Open the launcher, press Mods, check the settings and press 'Settings checked'. Then start Launch_Players.bat again."
            return $false
        }
        $known = Get-SetState $mod
        if ($known -and (Get-Sha $f) -ne $known) {
            Say "STOP: mods\$(Split-Path $f -Leaf) changed since Mod Profiles last saw it (a $mod update, or edited by hand)."
            Say "Start the launcher once so Mod Profiles can update every player's copy, check the settings in the Mods window, then start Launch_Players.bat again."
            return $false
        }
    }
    return $true
}
function Set-PlayerSettings($name) {
    foreach ($mod in $settingMods) {
        $f = Get-ModFile $mod
        if (-not $f) { continue }
        $mine = Join-Path $profD (($name -replace '[^A-Za-z0-9_-]', '_') + ".$mod.properties")
        if ((Test-Path $mine) -and -not (Select-String -Path $mine -Pattern '^\s*classname\s*=' -Quiet)) {
            Say "   $mod settings: $name's own copy is damaged; Mod Profiles repairs it when the game starts"
            continue
        }
        if (Test-Path $mine) {
            Copy-Item $mine $f -Force
            Set-SetState $mod (Get-Sha $f)
            Say "   $mod settings: $name's own"
        }
    }
}

# ---------------------------------------------------------------- SkloGraphics self-update
# SkloGraphics updates itself: it downloads the new version to mods\skloGraphics\update\staging, closes the game and a
# helper swaps the jar, then starts the game again. Windows can't swap the jar while ANY Wurm client still has it open,
# so no other player may start until the update is in.
$sgUpd = Join-Path $mods 'skloGraphics\update'
Add-Type -AssemblyName System.IO.Compression.FileSystem
function Get-SkloVersion($jar) {                     # version=... from skloGraphics/version.properties inside the jar
    if (-not (Test-Path $jar)) { return '' }
    try {
        $z = [IO.Compression.ZipFile]::OpenRead($jar)
        try {
            $e = $z.GetEntry('skloGraphics/version.properties'); if (-not $e) { return '' }
            $r = New-Object IO.StreamReader($e.Open()); $t = $r.ReadToEnd(); $r.Close()
            if ($t -match '(?m)^version=(\S+)') { return $Matches[1] }
        } finally { $z.Dispose() }
    } catch { }
    return ''
}
function Test-SkloStaged {                           # a downloaded update that is not installed yet
    $man = Join-Path $sgUpd 'staging\manifest.txt'
    if (-not (Test-Path (Join-Path $sgUpd 'staging\SkloGraphics.jar')) -or -not (Test-Path $man)) { return $false }
    $v = ''; foreach ($l in Get-Content $man) { if ($l -match '^version=(\S+)') { $v = $Matches[1] } }
    $cur = Get-SkloVersion (Join-Path $mods 'skloGraphics\SkloGraphics.jar')
    return [bool]($v -and $cur -and $v -ne $cur)
}
function Test-SkloUpdate {
    if (Test-SkloStaged) { return $true }
    $log = Join-Path $sgUpd 'helper.log'
    if ((Test-Path $log) -and ((Get-Date) - (Get-Item $log).LastWriteTime).TotalSeconds -lt 20) { return $true }  # helper busy
    return $false
}
function Wait-SkloUpdate {
    if (-not (Test-SkloUpdate)) { return $true }
    Say '   SkloGraphics is updating itself - the next player waits until the update is installed ...'
    $t = 0
    while ((Test-SkloUpdate) -and $t -lt 900) { Write-Host -NoNewline ("`r   updating ... {0,4} s " -f $t); Start-Sleep 5; $t += 5 }
    Write-Host ''
    if (Test-SkloUpdate) {
        Say '   The SkloGraphics update did not finish within 15 minutes (see mods\skloGraphics\update\helper.log).'
        return $false
    }
    Say '   SkloGraphics update installed; the game starts again ...'
    for ($s = $firstWait; $s -gt 0; $s--) { Write-Host -NoNewline ("`r   waiting {0,3} s while it loads ... " -f $s); Start-Sleep 1 }
    Write-Host "`r   loaded.                              "
    return $true
}

# ---------------------------------------------------------------- a run that was cut off
# Closing this window (or a PC restart) while a run goes on skips the tidying up at the end. What is left then:
#   LaunchConfig.ini.launchplayers                  the original LaunchConfig.ini
#   mods\modprofiles\state.properties.launchplayers, settings_state.properties.launchplayers   from before the run
#   mods\modprofiles\launch_run.txt, launch_start.properties                                  who was started, mods before
#   mods\modprofiles\next_player.txt                (from a launcher restart that never finished)
function Get-Leftovers {
    $set = Join-Path $mods 'modprofiles\settings_state.properties.launchplayers'
    $copies = @($settingMods | ForEach-Object { Join-Path $mods "modprofiles\launch_start.$_.properties" })
    $l = @(@($iniBk, $stBk, $set, $runF, $startF) + $copies | Where-Object { Test-Path $_ })
    # next_player.txt is also there for a moment while a launcher restarts: only a leftover when no game is running
    if ((Test-Path $nextF) -and ($l -or -not (Get-Process -Name 'WurmLauncher' -ErrorAction SilentlyContinue))) { $l += $nextF }
    return $l
}
function Read-Run {                                   # @{ Started = date; Names = @(...); Done = n }
    if (-not (Test-Path $runF)) { return $null }
    $r = @{ Started = ''; Names = @(); Done = 0 }
    foreach ($l in Get-Content $runF) {
        if ($l -match '^started=(.*)$') { $r.Started = $Matches[1] }
        elseif ($l -match '^player=(.+)$') { $r.Names += $Matches[1].Trim() }
        elseif ($l -match '^done=(\d+)') { $r.Done = [int]$Matches[1] }
    }
    return $r
}
function Write-Run($names, $done, $started) {
    $lines = @('# Launch_Players: the run going on now (removed when it ends). done = players started so far.', "started=$started", "done=$done")
    foreach ($n in $names) { $lines += "player=$n" }
    Set-Content -Path $runF -Value $lines -Encoding ASCII
}
function Read-StartMods {                             # the mods as they were before the cut-off run
    $f = $(if (Test-Path $startF) { $startF } elseif (Test-Path $stBk) { $stBk } else { $null })
    if (-not $f) { return $null }
    $m = @{}
    foreach ($l in Get-Content $f) { if ($l -match '^\s*([^#!@=][^=]*?)\s*=\s*(true|false)\s*$') { $m[$Matches[1]] = ($Matches[2] -eq 'true') } }
    return $m
}
function Remove-Leftovers {
    foreach ($f in Get-Leftovers) { Remove-Item $f -Force; Say "   removed $(Split-Path $f -Leaf)" }
}
# Clean up and keep the mods as they are now (the game has already noted them for the player it last used)
function Invoke-Tidy {
    if (Test-Path $iniBk) { Copy-Item $iniBk $ini -Force; Say '   LaunchConfig.ini put back (no player logs in by itself)' }
    Remove-Leftovers
}
# Undo: the mod files, their settings and LaunchConfig.ini back to how they were before the run
function Invoke-Undo {
    if (Test-Path $iniBk) { Copy-Item $iniBk $ini -Force; Say '   LaunchConfig.ini put back' }
    $m = Read-StartMods
    if ($m) { Set-Mods $m; Say '   mod files switched back to how they were before the run' }
    foreach ($mod in $settingMods) {
        $copy = Join-Path $mods "modprofiles\launch_start.$mod.properties"
        $f = Get-ModFile $mod
        if ((Test-Path $copy) -and $f -and (Get-SetState $mod) -eq (Get-Sha $f)) { Copy-Item $copy $f -Force; Say "   $mod settings put back" }
        if (Test-Path $copy) { Remove-Item $copy -Force }
    }
    if (Test-Path $setStBk) { Copy-Item $setStBk $setState -Force }
    if (Test-Path $stBk) { Copy-Item $stBk $state -Force } elseif ($m) { Write-State '' $m }
    Remove-Leftovers
}
# The menu. Returns C (continue: the players still to start are in $script:resumeList), K or U (tidied up), Q (stop).
function Show-Recover {
    $left = @(Get-Leftovers)
    if (-not $left) { return 'K' }
    $run = Read-Run
    $open = @(Get-Process -Name 'WurmLauncher' -ErrorAction SilentlyContinue).Count
    Write-Host ''
    Say 'The last Launch_Players run was cut off before it could tidy up. Left behind:'
    foreach ($f in $left) { Write-Host "   $($f.Substring($here.Length + 1))" }
    $rest = @()
    if ($run) {
        $doneNames = @($run.Names | Select-Object -First $run.Done)
        $rest = @($run.Names | Select-Object -Skip $run.Done)
        Say ("It started {0}: {1} of {2} players started ({3})." -f $run.Started, $run.Done, $run.Names.Count, $(if ($doneNames) { $doneNames -join ', ' } else { 'none' }))
        if ($rest) { Say "Not started yet: $($rest -join ', ')" }
    } else {
        Say 'It is not known which players were started (that run was made by an older Launch_Players).'
    }
    Say $(if ($open) { "$open Wurm client(s) are running now; that is fine for every choice below." } else { 'No Wurm client is running now.' })
    Write-Host ''
    if ($rest) { Write-Host "   C  Continue: start $($rest -join ', '), then tidy up as usual" }
    Write-Host '   K  Clean up and keep the mods as they are now (the files above are deleted)'
    Write-Host '   U  Undo: put the mods, their settings and LaunchConfig.ini back to how they were before that run, then delete the files above'
    Write-Host '   Q  Quit and leave everything as it is'
    while ($true) {
        $a = (Read-Host 'Your choice').Trim().ToUpper()
        if ($a -eq 'C' -and $rest) {
            if (Test-Path $iniBk) { Copy-Item $iniBk $ini -Force }
            if (Test-Path $nextF) { Remove-Item $nextF -Force }
            $script:resumeList = $rest
            return 'C'
        }
        if ($a -eq 'K') { Invoke-Tidy; Say 'Tidied up.'; return 'K' }
        if ($a -eq 'U') { Invoke-Undo; Say 'Back to how it was before that run.'; return 'U' }
        if ($a -eq 'Q') { return 'Q' }
    }
}

# ---------------------------------------------------------------- run
$resume = $null
if (Get-Leftovers) {
    $choice = Show-Recover
    if ($choice -eq 'Q') { Say 'Nothing changed.'; exit 0 }
    if ($choice -eq 'C') { $resume = $script:resumeList }
    else {
        if ($Recover) { exit 0 }
        Write-Host ''
        if ((Read-Host 'Start the players in Launch_Players.txt now? (Y/N)').Trim().ToUpper() -ne 'Y') { exit 0 }
    }
} elseif ($Recover) {
    Say 'Nothing to tidy up: the last run ended normally.'
    exit 0
}
if ($resume) {                                        # continue: the players not started yet, with their own lines
    $byName = @{}; foreach ($p in $players) { $byName[$p.Name] = $p }
    $players = @(foreach ($n in $resume) {
        if ($byName.ContainsKey($n)) { $byName[$n] } else { [pscustomobject]@{ Name = $n; Server = $defServer; Port = $defPort; Password = '' } }
    })
}

if (-not $players) { Say 'No characters are picked: run Launch_Players_Setup.bat.'; exit 1 }

# an update waiting to be installed while a Wurm client is open: it can never install (the open client keeps the old
# jar), and the game would restart over and over
if ((Test-SkloStaged) -and (Get-Process -Name 'WurmLauncher' -ErrorAction SilentlyContinue)) {
    Say 'A SkloGraphics update is waiting to be installed, but a Wurm client is still running and keeps the old file open.'
    Say 'Close EVERY Wurm client (check Task Manager for WurmLauncher), then run Launch_Players again.'
    exit 1
}
if (-not (Test-Settings)) { exit 1 }

# what to put back at the end: for a continued run, how it was before the first part of it
$startMods = $(if ($resume) { Read-StartMods } else { $null })
if (-not $startMods) { $startMods = Get-Mods }
$startSettings = @{}
foreach ($mod in $settingMods) {
    $copy = Join-Path $mods "modprofiles\launch_start.$mod.properties"
    $f = Get-ModFile $mod
    if ($resume -and (Test-Path $copy)) { $startSettings[$mod] = [IO.File]::ReadAllBytes($copy) }
    elseif ($f) { $startSettings[$mod] = [IO.File]::ReadAllBytes($f); Copy-Item $f $copy -Force }
}
if ((Test-Path $setState) -and -not (Test-Path $setStBk)) { Copy-Item $setState $setStBk }
if (-not (Test-Path $iniBk)) { Copy-Item $ini $iniBk }           # left from a run that was cut off? keep the original
if ((Test-Path $state) -and -not (Test-Path $stBk)) { Copy-Item $state $stBk }
if (-not (Test-Path $startF)) {
    $lines = @('# Launch_Players: the mod files before this run (removed when it ends)')
    foreach ($k in ($startMods.Keys | Sort-Object)) { $lines += "$k=$($startMods[$k].ToString().ToLower())" }
    Set-Content -Path $startF -Value $lines -Encoding ASCII
}
$runStarted = Get-Date -Format 'yyyy-MM-dd HH:mm'
$runNames = @($players | ForEach-Object { $_.Name })
Write-Run $runNames 0 $runStarted
$iniText = Get-Content $iniBk
$next = 0
foreach ($l in $iniText) { if ($l -match '^JvmParam(\d+)=') { $next = [Math]::Max($next, [int]$Matches[1] + 1) } }

try {
    $i = 0
    foreach ($p in $players) {
        $i++
        if ($i -gt 1 -and -not (Test-Settings)) { Say 'The players not started yet are skipped.'; break }
        Say ("{0}/{1}: {2}{3}" -f $i, $players.Count, $p.Name, $(if ($p.Server) { " -> $($p.Server):$($p.Port)" } else { ' (no server: pick it and press Connect)' }))
        $prof = Read-Profile $p.Name
        if ($prof) { Set-Mods $prof; Say "   mods: $($p.Name)'s profile" } else { Say "   mods: as they are (no profile for $($p.Name) yet - pick the player in the launcher once to make one)" }
        Set-PlayerSettings $p.Name
        Write-State $p.Name (Get-Mods)
        $params = @("-Dmodprofiles.player=$($p.Name)")
        if ($p.Server) { $params += "-Dmodprofiles.server=$($p.Server)"; $params += "-Dmodprofiles.port=$($p.Port)" }
        if ($p.Password) { $params += "-Dmodprofiles.password=$($p.Password)" }
        $out = @(); $k = $next
        foreach ($l in $iniText) { $out += $l }
        foreach ($x in $params) { $out += "JvmParam$k=$x"; $k++ }
        Set-Content -Path $ini -Value $out -Encoding ASCII
        Start-Process -FilePath $exe -WorkingDirectory $here
        Write-Run $runNames $i $runStarted
        $w = $(if ($i -eq 1) { $firstWait } else { $wait })
        for ($s = $w; $s -gt 0; $s--) { Write-Host -NoNewline ("`r   waiting {0,3} s while it loads ... " -f $s); Start-Sleep 1 }
        Write-Host "`r   loaded.                              "
        $updated = Wait-SkloUpdate
        # the game has read LaunchConfig.ini by now (also after a SkloGraphics restart): put it back straight away,
        # so closing this window early can't leave a player in it (WurmLauncher.exe would then log that player in)
        Copy-Item $iniBk $ini -Force
        if (-not $updated) { Say 'The players not started yet are skipped.'; break }
    }
}
finally {
    Copy-Item $iniBk $ini -Force; Remove-Item $iniBk
    Set-Mods $startMods
    # put the settings files back, unless a mod update changed them meanwhile (then the update's file stays)
    foreach ($mod in @($startSettings.Keys)) { $f = Get-ModFile $mod; if ($f -and (Get-SetState $mod) -eq (Get-Sha $f)) { [IO.File]::WriteAllBytes($f, $startSettings[$mod]) } }
    if (Test-Path $setStBk) { Copy-Item $setStBk $setState -Force; Remove-Item $setStBk }
    if (Test-Path $stBk) { Copy-Item $stBk $state -Force; Remove-Item $stBk } else { Write-State '' $startMods }
    foreach ($f in @($runF, $startF) + @($settingMods | ForEach-Object { Join-Path $mods "modprofiles\launch_start.$_.properties" })) { if (Test-Path $f) { Remove-Item $f -Force } }
    Say 'LaunchConfig.ini and the mod files are back as they were.'
}
