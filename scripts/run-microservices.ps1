<#
 Démarre les 4 services avec PostgreSQL. Utiliser -Profile h2 pour une démo temporaire.
 Prérequis : cd backend; .\mvnw.cmd -DskipTests package
 Arrêt : Ctrl+C ou fermeture des processus java lancés.
#>
param([string]$Profile = 'prod')

$backend = Join-Path $PSScriptRoot '..\backend' | Resolve-Path
$envFile = Join-Path $PSScriptRoot '..\.env'
if (Test-Path $envFile) {
    foreach ($line in Get-Content $envFile) {
        if ($line -match '^\s*([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*?)\s*$') {
            $name = $Matches[1]
            $value = $Matches[2]
            if ($value.Length -ge 2 -and (($value.StartsWith('"') -and $value.EndsWith('"')) -or
                ($value.StartsWith("'") -and $value.EndsWith("'")))) {
                $value = $value.Substring(1, $value.Length - 2)
            }
            if (-not [Environment]::GetEnvironmentVariable($name, 'Process')) {
                [Environment]::SetEnvironmentVariable($name, $value, 'Process')
            }
        }
    }
}
if ($Profile -ne 'h2' -and (-not $env:JWT_SECRET -or -not $env:INTERNAL_API_KEY)) {
    throw 'JWT_SECRET et INTERNAL_API_KEY doivent être définis dans .env ou dans l’environnement.'
}
$services = @(
    @{ Name = 'identity-service'; Port = 8081 },
    @{ Name = 'core-service';     Port = 8082 },
    @{ Name = 'analyse-service';  Port = 8083 },
    @{ Name = 'gateway';          Port = 8080 }
)

$java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin\java.exe' } else { 'java' }

$procs = foreach ($s in $services) {
    $jar = Get-ChildItem (Join-Path $backend "$($s.Name)\target") -Filter "$($s.Name)-*.jar" |
        Where-Object { $_.Name -notlike '*original*' } | Select-Object -First 1
    if (-not $jar) { throw "Jar introuvable pour $($s.Name) : lancez mvnw package" }
    Write-Host "Démarrage $($s.Name) sur le port $($s.Port)"
    Start-Process $java -ArgumentList "-jar `"$($jar.FullName)`" --spring.profiles.active=$Profile --server.port=$($s.Port)" -WorkingDirectory $backend -PassThru -NoNewWindow
}

Write-Host "Gateway : http://localhost:8080 (Ctrl+C pour arrêter)"
try { Wait-Process -Id $procs.Id } finally { $procs | Where-Object { -not $_.HasExited } | ForEach-Object { Stop-Process -Id $_.Id } }
