# AulaPro — Etapas 1 y 2 (versión 0.2.0)

App Android nativa (Kotlin, Jetpack Compose, Material 3, MVVM, Room). Funciona sin Internet.

## Estado de verificación (07/12/2026)
- La Etapa 1 (0.1.0) compiló en GitHub Actions y se probó en el teléfono.
- 0.2.0: 27 pruebas unitarias, migración de base de datos 1→2 comparada con las entidades en SQLite,
  tipos de datos y ViewModels revisados con sustitutos.
- **NO compilado todavía:** pantallas nuevas, recordatorios (WorkManager) ni Room/KSP de las tablas nuevas.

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

## Etapa 2
- Horario semanal; cortes con porcentajes y fechas; actas y adjuntos; calendario (mes, semana, día);
  aviso diario; pendientes; apuntes; documentos.
- Los adjuntos se copian a la memoria privada de la app (máx. 25 MB). Al desinstalar se pierden.

## Pendiente
- Etapa 3: calificaciones, fórmulas, simulador
- Etapa 4: exportaciones restantes, Google Drive, pruebas integrales, APK final
