# AulaPro — Etapa 1

App Android nativa (Kotlin, Jetpack Compose, Material 3, MVVM, Room). Funciona sin Internet.

## Estado de verificación (06/12/2026)
- Probado: 20 pruebas unitarias (asistencia, importación, exportación), 20 consultas SQL en SQLite,
  lectura/escritura XLSX cruzada con openpyxl y LibreOffice.
- Revisado con sustitutos de las librerías: tipos de la capa de datos y ViewModels.
- **NO compilado todavía:** interfaz Compose, Room/KSP y configuración Gradle de Android
  (el entorno de desarrollo no tenía acceso al SDK de Android). Pueden aparecer errores en la primera compilación.

## Generar el APK

### Opción A: Android Studio (recomendada)
1. Instalar Android Studio.
2. Descomprimir el proyecto y abrir la carpeta `AulaPro` (File > Open).
3. Esperar la sincronización de Gradle (necesita Internet la primera vez). No aceptar actualizaciones de versiones por ahora.
4. Pruebas: en la terminal de Android Studio, `.\gradlew testDebugUnitTest`
5. APK: `.\gradlew assembleDebug`
6. Resultado: `app/build/outputs/apk/debug/app-debug.apk`

### Opción B: GitHub Actions (sin instalar nada)
1. Crear un repositorio **privado** y subir todo el contenido, incluida la carpeta oculta `.github`
   (GitHub Desktop lo hace bien).
2. Pestaña Actions > "Compilar AulaPro" > descargar el artefacto `AulaPro-debug-apk`.

## Instalar en el teléfono (Android 8 o superior)
1. Pasar `app-debug.apk` al teléfono (cable o Drive).
2. Abrirlo y permitir "Instalar apps desconocidas" para esa app.
3. Para actualizar, instalar encima. **No desinstalar: se borran los datos.**

## Estructura (app/src/main/java/com/aulapro)
- `domain/`  reglas de negocio en Kotlin puro (asistencia, estudiantes, importación)
- `files/`   CSV, XLSX e informes
- `data/`    Room (entidades, DAO) y repositorio
- `ui/`      pantallas, ViewModels, tema y navegación

## Decisiones
- XLSX propio y pequeño en vez de Apache POI (muy pesado en Android). Lee valores, no estilos ni .xls antiguos.
- Una clase por grupo y por día.
- Retirar a un estudiante desactiva la matrícula; el historial se conserva.
- Modo claro/oscuro según el sistema.
- `allowBackup=false`: los datos no salen del teléfono. **No hay copias de seguridad hasta la Etapa 4.**
- `keystore/debug.keystore` es una llave de depuración (contraseña estándar) para poder actualizar sin perder datos.
  No sirve para publicar en Play Store.
- Cambios de esquema: subir versión y escribir una Migration; nunca migración destructiva.

## Pendiente
- Etapa 2: horarios, cortes, actas, calendario, pendientes, apuntes (y sus tarjetas en el inicio)
- Etapa 3: calificaciones, fórmulas, simulador
- Etapa 4: exportaciones restantes, Google Drive, pruebas integrales, APK final
