# Compilador accesible

App de Android para personas ciegas o con baja visión que permite compilar
aplicaciones Android sin entrar a la página de GitHub. Una sola pantalla,
botones grandes, avisos para TalkBack y voz propia.

## Qué hace
- Solo pide tu token de GitHub. Con el puro token, el botón
  "Cargar mis repositorios con mi token" muestra todos los repositorios
  que ya tienes creados como botones para elegir uno, sin escribir la URL.
  También puedes pegar la URL del repositorio si prefieres.
- Crear repositorios nuevos, públicos o privados, desde la misma app
  con el puro token; el repositorio creado queda elegido automáticamente.
- Elegir el ZIP de un proyecto Android y subirlo todo en un solo commit
  (incluido el workflow; si el ZIP no trae workflow, agrega uno estándar).
- Arrancar la compilación en GitHub Actions y avisar el progreso en voz alta.
- Descargar el APK resultante, guardarlo en Descargas y abrir el instalador.
- Compilar el repositorio de la URL sin subir nada, revisar la última
  compilación y descargar su APK.

## Cómo se usa
1. Crea tu repositorio en GitHub o desde la app con el botón
   "Crear repositorio público" o "Crear repositorio privado".
2. En la app pega tu token y la URL del repositorio, por ejemplo
   https://github.com/tu-usuario/tu-repositorio
3. Elige el ZIP de tu proyecto y toca "Subir el proyecto y compilar".
4. La app hace todo su trabajo y al terminar descarga el APK.

## Token necesario
En GitHub: Settings → Developer settings → Personal access tokens →
Tokens (classic) → Generate new token, marcando los permisos **repo**
y **workflow**. La app trae un botón que abre esa página con los
permisos ya marcados. El token se guarda solo en el teléfono.

Requiere Android 10 o superior e internet para hablar con GitHub.
