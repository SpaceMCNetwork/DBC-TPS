# DBC TPS

Plugin para servidores híbridos de Minecraft **1.7.10** con multiplicadores temporales de TPS (Training Points) para **Dragon Block C**.

> Versión 1.1. En desarrollo: pruébalo en un servidor de pruebas antes de usarlo en producción.

## Requisitos

- Java 8
- Servidor híbrido 1.7.10 con Dragon Block C y JRMCore
- PlaceholderAPI compatible con 1.7.10 (opcional, para los placeholders)

## Instalación

1. Descarga `DBCTps.jar` desde **Actions**, en los **Artifacts** de la última ejecución correcta.
2. Con el servidor apagado, cópialo en `plugins/`.
3. Enciende el servidor.

No reemplaces el `.jar` con el servidor encendido ni uses `/reload`.

## Comandos

| Comando | Descripción |
|---|---|
| `/dbctps info [jugador]` | Multiplicador y boosts activos |
| `/dbctps give <jugador> <cantidad>` | Da TPS a un jugador conectado, con su multiplicador |
| `/dbctps global <mult> <tiempo>` | Activa o pone en cola un boost global |
| `/dbctps personal <jugador> <mult> <tiempo>` | Da un boost personal |
| `/dbctps stop` | Termina el boost global activo |
| `/dbctps clearqueue` | Vacía la cola de globales |
| `/dbctps clear <jugador>` | Quita los boosts personales de un jugador |

Ver tu propia información no requiere permisos. Todo lo demás requiere `dbctps.admin` (OP por defecto).

Tiempos: `30s`, `10m`, `2h`, `1d` o combinados como `1h30m`. Multiplicador: mayor que 1 y hasta 100.

## Cómo funcionan los multiplicadores

- Se suman solo las partes extra: x1.2 + x1.5 = **x1.7**.
- Un global x2 más un personal x1.5 dan **x2.5**.
- Solo hay un global activo; los demás esperan en cola.
- El tiempo se detiene con el servidor apagado. El de los boosts personales también se detiene con el jugador desconectado.
- Se multiplica cualquier aumento de TP, incluidos los dados por comandos como `/jrmctp`.

## Configuración (`config.yml`)

```yaml
bossbar: "&6&lX%multiplier% TPS BOOST GLOBAL &7| &fTiempo restante&7: &e%time_remaining%"
# %number% = TPS recibidos, %multiplicador% = multiplicador. Vacio ("") lo desactiva
tp-message: "&aHas conseguido %number% TPS. (x%multiplicador%)"
```

- La bossbar admite como máximo 64 caracteres, contando los códigos de color.
- El mensaje muestra los miles con punto (`2.000`) y el multiplicador con decimal (`x1.0`).
- Un `config.yml` ya existente no se actualiza solo: añade las líneas nuevas a mano. Reinicia después de editarlo.

Los boosts se guardan en `data.yml` (se escribe de forma atómica). Al arrancar se deja una copia en `data.yml.bak`; una entrada inválida se omite con un aviso en consola en vez de impedir que el plugin cargue.

## Placeholders

| Placeholder | Muestra |
|---|---|
| `%dbctps_multiplier%` | Multiplicador total del jugador |
| `%dbctps_global_multiplier%` | Multiplicador global (1 si no hay) |
| `%dbctps_global_time%` | Tiempo restante del global |
| `%dbctps_global_active%` | Si o No |
| `%dbctps_queue%` | Globales en cola |
| `%dbctps_personal_multiplier%` | Multiplicador personal (1 si no hay) |
| `%dbctps_personal_time%` | Tiempo del personal que vence primero |

## Compilar

GitHub Actions compila el plugin en cada push o pull request, usando `.github/workflows/main.yml`. Ese workflow genera declaraciones mínimas de las APIs de Bukkit y PlaceholderAPI solo para compilar.

## Créditos

Dragon Block C y JRMCore son obra de JinRyuu. Este proyecto no está afiliado con sus autores.
