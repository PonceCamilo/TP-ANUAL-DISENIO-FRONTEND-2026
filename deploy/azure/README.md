# Azure: DonaTrack con HTTPS

La web es publica. Backend y observabilidad funcionan en la VM; sus puertos
solo son accesibles desde la red interna o por tunel SSH. Caddy administra
HTTPS y envia las visitas al frontend (es un proxy). No cambia el funcionamiento local.

## Acceso a la aplicación

Web:
https://donatrack-tp.northcentralus.cloudapp.azure.com

Ingreso de administración:
https://donatrack-tp.northcentralus.cloudapp.azure.com/admin/ingreso

La aplicación funciona completamente en Azure: frontend, backend y bases.
Los usuarios no necesitan ejecutar nada en sus computadoras.

Las contraseñas se comparten por un medio privado; no se guardan en este README.

## Encender y apagar la VM

Requiere una cuenta de Azure con permisos sobre la VM.

1. Entrar al portal de Azure.
2. Abrir Máquinas virtuales → donatrack-vm.
3. Presionar Iniciar.
4. Esperar a que los servicios arranquen y comprobar.

Para apagarla, usar Detener en Azure y verificar el estado
“Detenida (desasignada)”. No eliminar la VM ni sus discos.

## Acceso por SSH

Cada integrante que administre la VM necesita su propia clave autorizada.
Los siguientes comandos asumen acceso al usuario azureuser.

Desde PowerShell:

```powershell
ssh -i "RUTA_A_TU_CLAVE_PRIVADA" azureuser@donatrack-tp.northcentralus.cloudapp.azure.com
```

## Observabilidad y n8n
Las herramientas funcionan en Azure y no están publicadas en Internet.
Para acceder desde una computadora del equipo, abrir este túnel
en otra ventana de PowerShell y mantenerla abierta:

```powershell
ssh -i "RUTA_A_TU_CLAVE_PRIVADA" -N -L 3000:127.0.0.1:3000 -L 19090:127.0.0.1:9090 -L 19411:127.0.0.1:9411 -L 15678:127.0.0.1:5678 azureuser@donatrack-tp.northcentralus.cloudapp.azure.com
```

## Recordatorio de rutas de observabilidad
Grafana - http://localhost:3000
Prometheus - http://localhost:19090
Zipkin - http://localhost:19411
n8n - http://localhost:15678


## Acceso a n8n
1. Abrir un tunel:
  ssh -i "$env:USERPROFILE\.ssh\donatrack" -N -L 15678:127.0.0.1:5678 azureuser@donatrack-tp.northcentralus.cloudapp.azure.com

2. Entrar a: http://localhost:15678/

3. Ingresá con una cuenta de n8n e inicia el flujo