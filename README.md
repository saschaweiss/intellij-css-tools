# CSS Tools

Visual helpers for CSS, SCSS and LESS in PhpStorm and other JetBrains IDEs – starting with a DevTools-style box-shadow editor.

**CSS Tools** brings the visual CSS tools you know from browser DevTools into PhpStorm and other JetBrains IDEs. Instead of tweaking values by hand and reloading the browser, you edit them visually, right where the code lives.

Works with CSS, SCSS and LESS, including variables (`var()`, `$var`, `@var`).

## Features

- **Shadow Editor** – edit `box-shadow` and `text-shadow` visually: offset pad, blur, spread, inset and color, with multiple shadows and one-step undo *(in progress)*
- more tools coming

## Development

```bash
./gradlew test     # unit tests
./gradlew runIde   # PhpStorm sandbox with the plugin
```

### Structure

- `color/` – color core: hex (3/4/6/8), rgb/rgba, hsl/hsla, named colors
- `shadow/` – parser and formatter for `box-shadow` / `text-shadow`
- `ui/` – IDE integration (gutter icon, editor popup)
