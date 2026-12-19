# dprint-java

dprint-java is a [dprint](https://dprint.dev) plugin that formats Java code with [google-java-format](https://github.com/google/google-java-format). The plugin is a WebAssembly file built from google-java-format's own sources, so it formats exactly like `google-java-format` and needs no Java runtime on the machine that runs it.

## Usage

Add the plugin to your dprint configuration.

```json
{
  "$schema": "https://dprint.dev/schemas/v0.json",
  "plugins": [
    "https://github.com/mridang/dprint-java/releases/download/v1.0.0/java.wasm"
  ],
  "includes": ["**/*.java"]
}
```

```bash
dprint fmt
```

The plugin removes unused imports and sorts the rest, like `google-java-format --fix-imports-only` does.

## Configuration

Set `style` to `aosp` in the `java` section to use the AOSP style with four-space indents. The default style is Google.

```json
{
  "java": {
    "style": "aosp"
  }
}
```

## Building

The build needs JDK 21, which `devbox shell` installs. Gradle downloads the pinned Binaryen itself. `./gradlew wasm` writes `build/java.wasm`.

```bash
./gradlew wasm
./gradlew check
```

google-java-format is not copied into this repository. The build fetches a pinned commit and applies `patches/google-java-format.patch`, which removes the use of files, reflection and a few JDK APIs that WebAssembly does not have. The Wasm is built with TeaVM 0.12.3, the last release with a plain linear-memory WebAssembly backend. `src/teavmPlugin` is a TeaVM compiler plugin that redirects the JDK calls that TeaVM lacks and removes the use of files from the Java compiler.

## License

Apache License 2.0.
