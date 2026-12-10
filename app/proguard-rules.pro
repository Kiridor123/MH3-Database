# Reglas de R8 para MH4U Database.
# Las imágenes se piden por nombre con resources.getIdentifier(); no se encogen recursos (isShrinkResources = false),
# así que no hace falta nada más. Se conserva la información de líneas para poder leer errores.
-keepattributes SourceFile,LineNumberTable
-dontwarn kotlinx.coroutines.**
