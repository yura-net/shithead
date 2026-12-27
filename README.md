# Shithead

desktop/iOS/android version of the card game Shithead

https://en.wikipedia.org/wiki/Shithead_(card_game)

uses Lobby for multiplayer

https://lobby.sourceforge.io/

build using gradle with JDK 17 to 25

on Java 8 only the server can be built: `./gradlew --configure-on-demand :server:build`

on Java 26 or newer, set `org.gradle.java.home=/path/to/jdk-21` in `~/.gradle/gradle.properties`
