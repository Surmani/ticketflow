# Contributing

## Requirements
- Java 21
- Docker (for the local infrastructure)
- No Maven installation needed: use the wrapper (`./mvnw` on Linux/macOS/WSL, `.\mvnw.cmd` on Windows)

## Build
```bash
./mvnw verify
```

## Code quality
The build fails when code is not formatted or breaks a Checkstyle rule. Both run in the `validate` phase, so problems show up before compilation.

| Tool | What it checks | How to fix |
|------|----------------|------------|
| [Spotless](https://github.com/diffplug/spotless) + [Palantir Java Format](https://github.com/palantir/palantir-java-format) | Formatting (4-space indentation, 120 columns, import order, unused imports) | `./mvnw spotless:apply` |
| [Checkstyle](https://checkstyle.org/) (`config/checkstyle/checkstyle.xml`) | Naming, star imports, missing braces, likely bugs, `System.out`/`printStackTrace` (use a logger) | Fix the reported line |

Run `./mvnw spotless:apply` before committing.

IntelliJ IDEA users can install the *palantir-java-format* plugin so the IDE formats code the same way as the build.
