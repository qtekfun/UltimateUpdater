# UltimateUpdater (Actualizador)

[English](README.md)

Actualiza la versión `play` de [UltimateMaps](https://github.com/qtekfun/UltimateMaps) sin que desaparezca de Android Auto.

## Por qué existe

Android Auto solo muestra un navegador si Android tiene anotadas dos cosas:

| Dato | Valor que hace falta | Lo que deja una descarga normal |
| --- | --- | --- |
| Quién pidió la instalación | el instalador del sistema (`com.google.android.packageinstaller`) | el navegador o el actualizador que la hizo |
| Quién la instaló | Play Store (`com.android.vending`) | ese mismo navegador o actualizador |

«Fuentes desconocidas» sirve para las apps de música, no para los navegadores. Y cada actualización vuelve a escribir esos datos: basta con
actualizar desde otro sitio para que Mapas desaparezca del coche.

`pm install -i com.android.vending` no basta: cambia el segundo dato, pero el primero pasa a ser la consola. Lo que funciona es abrir el
instalador del sistema y decirle de dónde viene el archivo. Android solo lo acepta de quien tiene permisos de adb, y eso es lo que da
[Shizuku](https://shizuku.rikka.app).

## Cómo va una actualización

La pantalla tiene tres bloques: **1. Permisos** (Shizuku), **2. Buscar actualizaciones** y **3. Instalar**. No se descarga ni se instala nada hasta que tocas el botón.

1. **Comprobar.** Al abrirla, pide a GitHub las versiones de UltimateMaps y elige la más alta, incluidas las de prueba, que tenga un archivo
   `-play.apk` con su suma de comprobación.
2. **Comparar.** Lee la versión instalada y sus datos de origen. Ofrece actualizar si hay una más nueva, o «Volver a instalar» si ya es la
   última pero su origen no vale para el coche.
3. **Tu permiso.** Te dice la versión y el tamaño. Tocas «Descargar e instalar».
4. **Shizuku.** El botón funciona cuando Shizuku está en marcha y le has dado permiso, en el primer bloque.
5. **Descarga y comprobaciones.** El archivo va a la caché privada de la app. Se borra, sin instalar nada, si no coincide todo esto:
   - la suma SHA-256 que publica GitHub;
   - el nombre del paquete y el código de versión;
   - el certificado con el que se firma UltimateMaps, que está escrito en esta app.
6. **Instalador del sistema.** A través de Shizuku abre el instalador de Android con Play Store como origen. **Confirmas ahí.** Tus mapas y
   sitios se conservan, porque es una actualización.
7. **Resultado.** Al volver, lee otra vez los datos y dice si la versión quedó instalada como la acepta Android Auto.

El [README en inglés](README.md) detalla la orden exacta que se ejecuta con los permisos de Shizuku.

## Puesta en marcha

1. Instala [Shizuku](https://shizuku.rikka.app) y arráncalo (tras cada reinicio del móvil, salvo que arranque solo).
2. Instala el Actualizador y ábrelo.
3. Quita Mapas de cualquier otro actualizador, como Obtainium.
4. Tras la primera instalación, fuerza la detención de Android Auto, busca Mapas en «Personalizar menú de aplicaciones» y conecta el coche.

## Límites

- Android 12 o posterior, con el instalador de Google. No funciona en GrapheneOS, que no lo tiene.
- Según otros usuarios, el instalador de Samsung ignora el origen cuando la petición llega desde Shizuku.
- Google puede cambiar cómo comprueba Android Auto las apps en cualquier momento.
- Solo comprueba mientras está abierta: no hay avisos ni comprobaciones en segundo plano.

## Compilación

El APK lo compila y lo firma este repositorio: al subir una etiqueta `vX.Y.Z`, el flujo **Release** pasa las pruebas, genera el APK y lo
publica en GitHub.
