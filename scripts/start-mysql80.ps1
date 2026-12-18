$ErrorActionPreference='Stop'
$docker='D:\Dev\Tools\DockerDesktop\resources\bin\docker.exe'
$env:Path="$(Split-Path $docker);$env:Path"
$compose='D:\Dev\Docker\Compose\LegacyMySQL80\compose.yaml'
& $docker --context desktop-linux compose -f $compose up -d --no-recreate --wait --wait-timeout 120 mysql80
if ($LASTEXITCODE -ne 0) {throw 'Check Docker Desktop and LegacyMySQL80.'}
