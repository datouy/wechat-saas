$ErrorActionPreference = 'Stop'
$envFile = Join-Path $PSScriptRoot '..\.env.demo'

if (-not (Test-Path -LiteralPath $envFile)) {
  function New-DemoPassword {
    $bytes = [System.Security.Cryptography.RandomNumberGenerator]::GetBytes(24)
    return (($bytes | ForEach-Object { $_.ToString('x2') }) -join '')
  }
  @(
    'DEMO_ADMIN_PASSWORD=' + (New-DemoPassword),
    'DEMO_PLATFORM_PASSWORD=' + (New-DemoPassword)
  ) | Set-Content -LiteralPath $envFile -Encoding utf8
}

$settings = @{}
Get-Content -LiteralPath $envFile | ForEach-Object {
  if ($_ -match '^([^=]+)=(.+)$') { $settings[$matches[1]] = $matches[2] }
}

Push-Location (Join-Path $PSScriptRoot '..')
try {
  docker compose --env-file .env.demo -f docker-compose.demo.yml up -d --build
  Write-Host '管理台: http://127.0.0.1:15173'
  Write-Host '租户: t-default / admin'
  Write-Host ('管理员密码: ' + $settings['DEMO_ADMIN_PASSWORD'])
  Write-Host '平台: t-platform / platform'
  Write-Host ('平台密码: ' + $settings['DEMO_PLATFORM_PASSWORD'])
} finally {
  Pop-Location
}
