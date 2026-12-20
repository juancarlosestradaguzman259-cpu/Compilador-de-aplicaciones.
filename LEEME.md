# Compilador accesible

App de Android para personas ciegas o con baja visión que permite compilar
aplicaciones Android sin entrar a la página de GitHub. Una sola pantalla,
botones grandes, avisos para TalkBack y voz propia.

## Qué hace
- Guardar tu token, usuario y repositorio de GitHub (solo en el teléfono)
- Elegir el ZIP de un proyecto Android
- Crear el repositorio en GitHub si no existe
- Subir todo el proyecto en un solo commit (incluido el workflow;
  si el ZIP no trae workflow, agrega uno estándar)
- Arrancar la compilación en GitHub Actions y avisar el progreso en voz alta
- Descargar el APK resultante, guardarlo en Descargas y abrir el instalador
- Compilar un repositorio que ya está en GitHub, revisar la última
  compilación y descargar su APK

## Token necesario
En GitHub: Settings → Developer settings → Personal access tokens →
Tokens (classic) → Generate new token, marcando los permisos **repo**
y **workflow**. La app trae un botón que abre esa página con los
permisos ya marcados.

## Cómo obtener el APK de esta app
1. Sube todo el contenido de esta carpeta a un repositorio de GitHub
   (incluidas las carpetas .github y app).
2. En la pestaña Actions, la compilación arranca sola o con Run workflow.
3. Descarga el artefacto CompiladorAccesible-APK e instala el APK.

Requiere Android 10 o superior e internet para hablar con GitHub.
