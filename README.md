# TécnoPC WiFi — Android

Aplicación Android para medir velocidad de Internet, revisar dispositivos conectados y consultar detalles de la red WiFi.

## Pantalla inicial y proveedor

Al abrir la aplicación, se consulta el metadato público de conexión de Cloudflare y se muestra el proveedor detectado, además de la ciudad y el país cuando están disponibles. Se reconocen marcas comunes como Netlife, Xtrim, CNT, Claro, Puntonet/Celerity, ETAPA EP, Telconet y Fibramax. Si la organización reportada no coincide con esos nombres, se muestra el nombre recibido.

La detección necesita Internet. Si usas VPN, proxy, datos móviles o una salida de Internet compartida, puede aparecer el proveedor de esa conexión de salida en lugar del contratado para tu casa.

## Actualizar la app desde GitHub

La app incluye Ajustes → Buscar actualización y Actualizar ahora. Cada envío a la rama main compila una APK y crea una versión de GitHub Release. La app consulta esa versión, descarga el APK y abre el instalador de Android para que confirmes la instalación.

### Configuración inicial obligatoria para actualizaciones

Android solo permite actualizar una aplicación instalada si la nueva APK está firmada con la misma clave. No subas la clave privada al repositorio. Antes de generar la primera APK que vayas a instalar, crea una clave de firma y guarda sus datos en GitHub Secrets.

1. En Windows, abre PowerShell y ejecuta:
   keytool -genkeypair -v -keystore tecnopc-release.jks -alias tecnopc -keyalg RSA -keysize 2048 -validity 10000
   Anota el alias y las contraseñas, y conserva una copia de tecnopc-release.jks en un lugar seguro. No la subas a GitHub ni la compartas por chat.
2. Convierte el archivo a Base64 en PowerShell:
   [Convert]::ToBase64String([IO.File]::ReadAllBytes((Join-Path (Get-Location) 'tecnopc-release.jks')))
   Ejecuta el comando desde la carpeta donde guardaste la clave; copia el resultado para pegarlo directamente en GitHub.
3. En GitHub, abre el repositorio y entra en Settings → Secrets and variables → Actions → New repository secret. Crea estos cuatro secretos:
   - KEYSTORE_BASE64: el resultado Base64.
   - KEYSTORE_PASSWORD: contraseña del archivo de firma.
   - KEY_ALIAS: tecnopc (o el alias que elegiste).
   - KEY_PASSWORD: contraseña de la clave.
4. Después sube el proyecto a main. La ejecución de Compilar APK y publicar actualización compilará el APK y creará un Release con ese archivo.
5. En la app instalada, entra a Ajustes → Buscar actualización y luego pulsa Actualizar ahora cuando aparezca una versión nueva. Android pedirá confirmar la instalación.

Si ya instalaste una APK anterior firmada con una clave distinta, desinstálala antes de instalar la primera APK firmada con esta clave estable. A partir de esa instalación, las siguientes versiones podrán actualizarse desde la app.

Los cuatro secretos son necesarios para publicar versiones compatibles con la actualización dentro de la app. Si falta alguno, Actions deja un artefacto de prueba, pero no publica un Release actualizable.

## Subir el proyecto

Extrae el ZIP y sube todo su contenido a la raíz del repositorio, incluida la carpeta oculta .github.

## Proyecto Android

El proyecto para Android Studio está dentro de la carpeta android/.

Licencia MIT.


