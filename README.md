
# Space Survivors

Survive three minutes in a sector while collecting XP for in-run upgrades and coins for permanent ship upgrades.

## Requirements

- JDK 25
- JUnit Platform Console Standalone 1.14.3 (for testing)

## Compile

Run the commands from the folder containing `Main.java`.

### Windows PowerShell

```powershell
$sources = Get-ChildItem -Path '.\*.java' -Name -File -Exclude '*Test.java'
javac -encoding UTF-8 -d bin $sources
```

### macOS and Linux

```sh
find . -maxdepth 1 -type f -name '*.java' ! -name '*Test.java' -exec javac -encoding UTF-8 -d bin {} +
```

## Run

From the same folder, launch the compiled game.

```sh
java -cp bin Main
```

On the title screen, choose **Level Select**, then **Sector 1** to start a run.

## Run in Ed

```sh
java Main.java
```

## JUnit Tests

### Compile

```sh
javac -cp junit-platform-console-standalone-1.14.3.jar *.java
```

### Run Tests

```sh
java -jar junit-platform-console-standalone-1.14.3.jar execute -cp . --scan-class-path
```

## Documentation

- [Decision Log and Grader Tour](DECISIONS.md)
- [Reflection](REFLECTION.md)
