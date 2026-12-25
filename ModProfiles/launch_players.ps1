# Launch_Players: starts every player in Launch_Players.txt, one after the other, each with its own mods.
# Started by Launch_Players.bat (which sits in the WurmLauncher folder, next to WurmLauncher.exe).
# LaunchConfig.ini holds a player only while that player's game starts; it is put back after each one.
# Launch_Players_Recover.bat (-Recover) tidies up after a run that was cut off (window closed, PC restarted ...):
# it can start the players that were not started yet, or remove what the run left behind.
param([switch]$Recover)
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
if (-not (Test-Path $list)) { Say "Launch_Players.txt not found ($list). Start the game once with Mod Profiles installed: it makes the file with all your players."; exit 1 }
if (-not (Test-Path (Join-Path $mods 'modprofiles.properties'))) { Say "The Mod Profiles mod is not installed (mods\modprofiles.properties): it does the logging in."; exit 1 }

# ---------------------------------------------------------------- the list
$wait = 10; $firstWait = 10; $defServer = ''; $defPort = '3724'; $players = @()
foreach ($raw in Get-Content $list) {
    $l = $raw.Trim()
    if ($l -eq '' -or $l.StartsWith('#')) { continue }
    if ($l -match '^first_wait\s*=\s*(\d+)') { $firstWait = [int]$Matches[1]; continue }
    if ($l -match '^wait\s*=\s*(\d+)') { $wait = [int]$Matches[1]; continue }
    if ($l -match '^server\s*=\s*(.*)$') { $defServer = $Matches[1].Trim(); continue }
    if ($l -match '^port\s*=\s*(\d+)') { $defPort = $Matches[1]; continue }
    $p = @($l.Split(';') | ForEach-Object { $_.Trim() })
    $players += [pscustomobject]@{ Name = $p[0]; Server = $(if ($p.Count -gt 1 -and $p[1]) { $p[1] } else { $defServer });
                                   Port = $(if ($p.Count -gt 2 -and $p[2]) { $p[2] } else { '' }); Password = $(if ($p.Count -gt 3) { $p[3] } else { '' }) }
}
if (-not $players) { Say 'No players in Launch_Players.txt.'; exit 1 }
foreach ($p in $players) { if (-not $p.Port) { $p.Port = $defPort } }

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
