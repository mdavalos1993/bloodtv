# Blood Mobile

Base experimental para Android y iOS a partir de [BloodTV](https://github.com/isbkch/bloodtv).
Uso no comercial bajo [PolyForm Noncommercial 1.0.0](LICENSE). Se conserva el aviso del autor original.
No se incluyen cuentas ni canales. Usa una fuente autorizada.

## Android y Android TV

En la raíz del repositorio, con Blood 0.0.26, JDK 21, SDK 35, NDK 27.1.12297006 y CMake 3.22.1, ejecuta
`./scripts/build_android`. En Linux define ANDROID_HOME. El script genera la biblioteca JNI y el APK ARM64
en `build/`. Para desarrollo también puedes abrir `android/` en Android Studio después de generar la biblioteca.
El APK preliminar se firma con la clave de prueba del entorno de compilación. Al cambiar la firma, tendrás que desinstalar la versión anterior y volver a cargar las listas. Conserva tus fuentes por separado.

El identificador de aplicación es `io.github.mdavalos1993.bloodmobile`. La interfaz compacta alterna
entre menú y canales. Abre el menú superior, añade una fuente y selecciona un grupo. En TV se mantienen
los dos paneles y la navegación con control remoto.

## iPhone y iPad

Usa macOS 15 o superior en Apple Silicon, Xcode 16 o superior y Blood 0.0.26.
Desde la raíz del repositorio ejecuta lo siguiente.

```sh
bash ios/test-core.sh
bash ios/build-core.sh
xcodebuild -project ios/BloodMobile.xcodeproj -scheme BloodMobile \
  -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build
open ios/BloodMobile.xcodeproj
```

Regenera las dos bibliotecas si cambias el núcleo en Blood. Elige un simulador ARM64 con iOS 17.4 o posterior.
Para un equipo físico configura tu equipo de firma en Xcode.

Prueba una lista M3U con direcciones HTTPS absolutas y señales HLS. Busca por nombre o grupo,
reproduce un canal, ciérralo y abre otro. También puedes ingresar una dirección HLS directamente.
El catálogo se guarda en memoria durante la sesión. La descarga del catálogo tiene un límite de 8 MiB.
En iOS quedan pendientes Xtream, EPG, cabeceras personalizadas y compatibilidad con flujos TS sin HLS.
