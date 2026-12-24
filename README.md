# ⚔️ TenseiCraft - Minecraft NeoForge Mod (1.21.1)

Mod RPG isekai de rol y progresión para **Minecraft 1.21.1** desarrollado sobre **NeoForge**. Incluye Misiones Principales guiadas, Sistema de Rango de Aventureros, Tarjeta de Gremio, Sliders de Control de Poder, Técnicas Espirituales, Cristales de Alma, Contratos Diarios, Reinos y Aldeas procedurales, el Abismo, El Gensokyo y jefes épicos.

---

## 🎮 Requisitos para jugar (versión 1.0.7)

### Juego y loader
| Requisito | Versión |
| --- | --- |
| Minecraft (Java Edition) | **1.21.1** |
| NeoForge | **21.1.x** (desarrollado con 21.1.251) |
| Java | **21** (los launchers modernos ya lo incluyen) |
| RAM asignada | 6 GB recomendados (4 GB mínimo) |

### Mods obligatorios (sin ellos el juego no arranca)
| Mod | Para qué |
| --- | --- |
| **TenseiCraft** (`tenseicraft-1.0.7.jar`) | El mod |
| **Iron's Spells 'n Spellbooks** (3.x para 1.21.1) | Grimorios, hechizos y la rueda de magia |
| **Iron's Lib** | Librería de Iron's Spells |
| **GeckoLib** | Animaciones (requerida por Iron's Spells) |
| **Curios API** (9.5.1 o superior) | Ranuras de accesorios |
| **Lodestone** (1.8.x) | Efectos visuales (VFX) |

### Mods muy recomendados (el mod está pensado con ellos)
| Mod | Para qué |
| --- | --- |
| **Better Combat** + **playerAnimator** + **Cloth Config** | Combos y animaciones de las espadas (TenseiCraft trae sus atributos de arma) |
| **Patchouli** | Libro guía dentro del juego |
| **Jade** | Muestra vida, rango y nombre de lo que mirás |
| **AppleSkin** | Saturación de la comida |

### Opcionales
- **CTOV** + **Lithostitched**: aldeas renovadas.
- **L_Ender's Cataclysm** + **Lionfish API**: jefes y mazmorras extra.
- **Sodium**, **Iris**, **FerriteCore**: rendimiento y shaders.

> Todo lo anterior viene listo en `MODS_ALPHA_AMIGOS.zip` (pedíselo a Pablo). Si usás ese zip, reemplazá el `tenseicraft-*.jar` viejo por el de la versión actual.

### Instalación
1. Instalá NeoForge 21.1.x para Minecraft 1.21.1 (o creá una instancia NeoForge en Prism / CurseForge / Modrinth).
2. Copiá los `.jar` de los mods a la carpeta `mods` de la instancia.
3. Iniciá el juego.

### 🔊 Packs de voz (opcionales)
La "Voz del Mundo" puede tener voz grabada con un paquete de recursos. En la carpeta [`resourcepacks/`](resourcepacks/) están:

| Pack | Idioma de la voz |
| --- | --- |
| `TenseiCraft-WorldVoice-EN.zip` | Inglés |
| `TenseiCraft-SekaiNoKoe-JA.zip` | Japonés |

Copiá el `.zip` (sin descomprimir) a la carpeta `resourcepacks` de la instancia y activalo en **Opciones → Paquetes de recursos**. Usá uno solo a la vez. Sin pack, el mod muestra el texto en pantalla con un sonido suave. El idioma del texto sigue al idioma del juego, no al del pack. En servidor, cada jugador elige el suyo.

---

## 📋 Requisitos para desarrollar

Antes de comenzar a trabajar en el proyecto, asegúrate de tener instalado en tu computadora:

1. **Java 21 JDK**:
   - Descarga e instala [Eclipse Temurin 21 (LTS)](https://adoptium.net/temurin/releases/?version=21) o Microsoft OpenJDK 21.
   - Asegúrate de tener la variable de entorno `JAVA_HOME` apuntando al JDK 21 y agregada a tu `Path`.
   - Verifica en terminal con:
     ```bash
     java -version
     ```
2. **Git**:
   - Descarga e instala [Git para Windows](https://git-scm.com/).
3. **Google Antigravity IDE**:
   - El entorno de desarrollo con IA para programar, compilar y probar.

---

## 🚀 Guía de Inicio Rápido (Setup Inicial)

### 1. Clonar el repositorio
Abre una terminal (PowerShell o Git Bash) en la carpeta donde guardas tus proyectos:
```bash
git clone https://github.com/PabloGRuiz/minecraft-mod.git
cd minecraft-mod
```

### 2. Abrir en Antigravity
Abre Antigravity y selecciona la carpeta clonada (`minecraft-mod`) como tu espacio de trabajo.

### 3. Mods complementarios de prueba (`run/mods`)
Para no saturar el repositorio de Git, los mods externos pesados (Cataclysm, Iron's Spells, CTOV, Better Combat, Sodium, etc.) están excluidos del repositorio.
- Pídele a Pablo el archivo `MODS_ALPHA_AMIGOS.zip`.
- Crea la carpeta `run/mods` dentro del proyecto si no existe.
- Descomprime todos los archivos `.jar` del zip dentro de `run/mods/`.
*(Esto te permitirá probar el mod en un entorno con todas las estructuras, aldeas ampliadas y animaciones de combate).*

### 4. Compilar por primera vez
Para verificar que el entorno descarga las dependencias de NeoForge y compila sin errores:
```bash
./gradlew compileJava
```

### 5. Probar el juego (Cliente de desarrollo)
Para abrir Minecraft con el mod cargado:
```bash
./gradlew runClient
```

---

## 🤖 Prompt de Arranque para tu Agente de Antigravity

Copia y pega el siguiente mensaje a tu agente de **Antigravity** en tu primer turno de chat. Esto le dará todo el contexto del mod, las convenciones de código y le pedirá verificar el entorno:

```text
¡Hola Antigravity! Voy a trabajar en conjunto en el desarrollo de este mod de Minecraft llamado "TenseiCraft".
El mod está desarrollado en Java 21 sobre NeoForge 1.21.1.

Por favor realiza lo siguiente:
1. Inspecciona la estructura del proyecto y familiarízate con las clases en src/main/java/com/pablo/tenseicraft/ (sistemas de RPG, misiones principales, datos en ModAttachments, entidades, eventos de renderizado de ki, misiones y generación de reinos).
2. Ejecuta un `./gradlew compileJava` en la terminal para verificar que el entorno de desarrollo y las librerías de NeoForge estén en orden y sin errores de compilación.
3. Confírmame qué herramientas y estado general tiene el mod para que podamos empezar a programar nuevas características.
```

---

## 🔀 Flujo de Trabajo en Equipo con Git (Para no pisarse)

Para que ambos puedan avanzar en paralelo de forma ordenada y sin conflictos de código:

### 1. Siempre sincronizar antes de empezar a trabajar
Antes de pedirle algo nuevo a tu Antigravity, descarga los últimos cambios de la rama principal:
```bash
git checkout main
git pull origin main
```

### 2. Crear una rama para tu tarea (Branching)
Nunca trabajen directamente sobre `main` a la vez. Crea una rama descriptiva para lo que vayas a implementar:
```bash
git checkout -b feature/nombre-de-tu-tarea
# Ejemplo: git checkout -b feature/nuevas-estructuras
```

### 3. Desarrollar con Antigravity
Pídele a Antigravity los cambios, pruebas o nuevas funciones que quieras agregar.

### 4. Guardar tus cambios (Commit & Push)
Cuando una característica esté lista y compiles con éxito (`./gradlew compileJava`):
```bash
git add .
git commit -m "Descripción clara de lo que hiciste"
git push origin feature/nombre-de-tu-tarea
```

### 5. Unir los cambios (Pull Request o Merge)
Entren a [GitHub](https://github.com/PabloGRuiz/minecraft-mod) y abran una **Pull Request** para revisar los cambios juntos y unirlos a `main`.

---

¡A disfrutar programando y creando juntos! 🎮✨
