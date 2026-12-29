# Run from Windows PowerShell or PowerShell 7. Never persist the API key.
$ErrorActionPreference = 'Stop'
$previousKey = $env:OPENAI_API_KEY
Push-Location $PSScriptRoot
try {
    if (-not $previousKey) {
        $secret = Read-Host 'OpenAI API key' -AsSecureString
        $env:OPENAI_API_KEY = [System.Net.NetworkCredential]::new('', $secret).Password.Trim()
    }
    if (-not $env:OPENAI_API_KEY) { throw 'Missing OpenAI API key.' }
    if ($env:LLM_BASE_URL -or $env:LLM_API_KEY) {
        throw 'Conflicting LLM_BASE_URL or LLM_API_KEY. Start a clean shell without those overrides.'
    }
    mvn spring-boot:run "-Dspring-boot.run.profiles=openai"
    if ($LASTEXITCODE -ne 0) { throw 'Spring Boot startup failed.' }
} finally {
    $env:OPENAI_API_KEY = $previousKey
    Pop-Location
}
