#!/usr/bin/env bash
# =============================================================================
# FidelCard — Setup automatico per Ubuntu 22.04 LTS
# Lenovo B5400 · Intel Core i5 · 16 GB RAM · 256 GB SSD
# =============================================================================
set -e

GREEN='\033[0;32m'; YELLOW='\033[1;33m'; RED='\033[0;31m'; NC='\033[0m'
info()  { echo -e "${GREEN}[INFO]${NC}  $*"; }
warn()  { echo -e "${YELLOW}[WARN]${NC}  $*"; }
error() { echo -e "${RED}[ERR]${NC}   $*"; exit 1; }

PROJECT_DIR="$(cd "$(dirname "$0")" && pwd)"
SDK_DIR="$HOME/Android/Sdk"
JAVA17="/usr/lib/jvm/java-17-openjdk-amd64"

echo ""
echo "============================================================"
echo "   FidelCard — Setup Ubuntu 22.04  |  Lenovo B5400"
echo "   Progetto: $PROJECT_DIR"
echo "============================================================"
echo ""

# 1. Dipendenze sistema
info "1/6  Dipendenze di sistema..."
sudo apt-get update -qq
sudo apt-get install -y openjdk-17-jdk wget curl unzip git \
    libc6:i386 libncurses5:i386 libstdc++6:i386 lib32z1 libbz2-1.0:i386 \
    libgl1-mesa-dev libglu1-mesa-dev libxtst6 libxrender1 libxi6 \
    android-sdk-platform-tools-common 2>/dev/null || true

# 2. Java 17 default
info "2/6  Java 17 default..."
[ -d "$JAVA17" ] && {
    sudo update-alternatives --set java  "$JAVA17/bin/java"  2>/dev/null || true
    sudo update-alternatives --set javac "$JAVA17/bin/javac" 2>/dev/null || true
}
java -version 2>&1 | head -1

# 3. Variabili ambiente
info "3/6  Variabili d'ambiente ~/.bashrc..."
if ! grep -q "ANDROID_HOME" ~/.bashrc; then
cat >> ~/.bashrc << EOF

# Android SDK / FidelCard
export JAVA_HOME=$JAVA17
export ANDROID_HOME=\$HOME/Android/Sdk
export ANDROID_SDK_ROOT=\$ANDROID_HOME
export PATH=\$PATH:\$JAVA_HOME/bin:\$ANDROID_HOME/platform-tools:\$ANDROID_HOME/tools
EOF
    info "Aggiunte a ~/.bashrc"
fi
export JAVA_HOME="$JAVA17"
export ANDROID_HOME="$SDK_DIR"
export PATH="$PATH:$JAVA17/bin:$SDK_DIR/platform-tools"

# 4. udev / plugdev
info "4/6  Regole udev ADB..."
sudo usermod -aG plugdev "$USER" 2>/dev/null || true
sudo udevadm control --reload-rules 2>/dev/null || true
sudo udevadm trigger 2>/dev/null || true

# 5. Gradle wrapper jar
info "5/6  gradle-wrapper.jar..."
JAR="$PROJECT_DIR/gradle/wrapper/gradle-wrapper.jar"
if [ ! -f "$JAR" ]; then
    wget -q --show-progress \
        "https://raw.githubusercontent.com/gradle/gradle/v8.2.0/gradle/wrapper/gradle-wrapper.jar" \
        -O "$JAR" 2>/dev/null || \
    curl -sSL \
        "https://raw.githubusercontent.com/gradle/gradle/v8.2.0/gradle/wrapper/gradle-wrapper.jar" \
        -o "$JAR" 2>/dev/null || \
    error "Scarica manualmente gradle-wrapper.jar da:\nhttps://github.com/gradle/gradle/raw/v8.2.0/gradle/wrapper/gradle-wrapper.jar\ne salvalo in: gradle/wrapper/"
fi
[ -f "$JAR" ] && info "gradle-wrapper.jar: OK ($(du -h "$JAR" | cut -f1))"

# 6. Permessi e local.properties
info "6/6  Permessi gradlew e local.properties..."
chmod +x "$PROJECT_DIR/gradlew"
echo "sdk.dir=$SDK_DIR" > "$PROJECT_DIR/local.properties"
info "local.properties: sdk.dir=$SDK_DIR"

echo ""
echo "============================================================"
echo "  Setup completato!"
echo "============================================================"
echo ""
echo "  Prossimi passi:"
echo "  1. Apri Android Studio (android-studio o dal launcher)"
echo "  2. File -> Open -> $PROJECT_DIR"
echo "  3. SDK Manager -> installa Platform 34, 26, Build-Tools 34.0.0"
echo "  4. Connetti telefono USB con Debug USB abilitato"
echo "  5. Premi Run ▶  oppure: ./gradlew assembleDebug"
echo ""
echo "  NOTA: fai logout/login per attivare il gruppo plugdev"
echo ""
