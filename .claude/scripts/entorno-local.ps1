# Valores locales de prueba de las variables que application.yaml exige sin default.
# Lo corren servidores.ps1 y verificar-bruno.ps1 de este repo, y el servidores.ps1 de financeapp-fr,
# que levanta el back de dev para su probador: una propiedad obligatoria nueva agrega aqui su valor,
# en el mismo change que la crea, y llega a los tres.
# Fija solo la variable que la terminal no trae. Este archivo se versiona: nunca un secreto.
$valores = [ordered]@{
    # telegram.enlace.bot-username (FIN-206): el usuario del bot en el enlace de vinculacion.
    TELEGRAM_BOT_USERNAME = 'financeapp_prueba_bot'
}
foreach ($nombre in $valores.Keys) {
    if (-not [Environment]::GetEnvironmentVariable($nombre)) {
        [Environment]::SetEnvironmentVariable($nombre, $valores[$nombre])
    }
}
