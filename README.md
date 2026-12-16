# TécnoPC WiFi

Aplicación de código abierto (licencia MIT) para **medir la velocidad de tu Internet** y **ver, nombrar y marcar los dispositivos conectados a tu red WiFi**. Disponible para Android y Windows.

## Funciones

- ⚡ Test de velocidad: descarga, subida y ping (servidores de Cloudflare).
- 📡 Escáner de red: lista los dispositivos conectados con IP y MAC (cuando el sistema la permite).
- 🏷️ Nombres personalizados: "TV sala", "Celular de Juan"… se guardan en tu equipo.
- ⚠ Detección de dispositivos nuevos: lo que no tiene nombre aparece como "Nuevo / desconocido".
- 🌙 Tema oscuro suave con texto de alto contraste.
- 🔐 Mi WiFi: red conectada y, en Windows, las redes guardadas con su clave (solo las de tu propio equipo).
- ⛔ Bloqueo: marca el dispositivo como bloqueado, copia su MAC y abre tu router para agregarlo al filtro MAC.

## Limitaciones (importante)

- **Una app no puede bloquear dispositivos por sí sola.** El bloqueo real se hace en el router (filtro de direcciones MAC). La app te ayuda a identificar al intruso y te lleva al router. Lo más seguro: cambiar la contraseña del WiFi.
- **Android 10 o superior** oculta las direcciones MAC a las apps. En ese caso los dispositivos se identifican por IP, que puede cambiar si el router la reasigna.
- En **Android** las claves de redes guardadas no son accesibles para las apps; la app abre los ajustes del sistema, donde puedes compartirlas con QR.
- En **Windows** leer algunas claves requiere ejecutar la app como administrador.
- El escaneo asume una red `/24` (por ejemplo `192.168.1.x`).
- Usa esta herramienta solo en tu propia red.

## Compilar

### Automático con GitHub Actions
Al subir el repositorio, las pestañas **Actions** generan:
- `TecnoPC-WiFi-apk` → APK de Android (debug, instalable).
- `TecnoPC-WiFi-exe` → ejecutable de Windows.

### Android (manual)
Abre la carpeta `android/` con Android Studio y pulsa **Build → Build APK(s)**.

### Windows (manual)
```
cd windows
python tecnopc_wifi.py                      # ejecutar
pip install pyinstaller
pyinstaller --onefile --noconsole --name TecnoPC-WiFi tecnopc_wifi.py
```

## Ideas para contribuir

- Identificar el fabricante con la base de datos OUI.
- Avisos automáticos cuando se conecte un dispositivo nuevo.
- Soporte para redes que no son `/24`.
- Historial de pruebas de velocidad.

## Licencia

MIT. Ver [LICENSE](LICENSE).
