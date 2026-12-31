# DBC TPS

Multiplicadores temporales de TP para Dragon Block C en servidores híbridos 1.7.10. Todavía sin probar en un servidor real.

## Comandos

| Comando | Descripción |
|---|---|
| `/dbctps info [jugador]` | Multiplicador y boosts activos |
| `/dbctps global <mult> <tiempo>` | Activa o pone en cola un boost global |
| `/dbctps personal <jugador> <mult> <tiempo>` | Da un boost personal |
| `/dbctps stop` | Termina el global activo |
| `/dbctps limpiarcola` | Vacía la cola de globales |
| `/dbctps quitar <jugador>` | Quita los boosts personales |

Todo excepto `info` propio requiere `dbctps.admin` (OP). Tiempo: `30s`, `10m`, `2h`, `1d`, `1h30m`.

## Reglas

- Se suman las partes extra: x1.2 + x1.5 = x1.7.
- Los globales van en cola. Los personales corren a la vez.
- El tiempo se detiene con el servidor apagado; el personal también con el jugador desconectado.
- Se multiplica **cualquier** aumento de TP, incluidos los dados por comandos.

La bossbar se configura en `config.yml` (máximo 64 caracteres con los códigos de color). Los datos se guardan en `data.yml`.

El `.jar` se genera con GitHub Actions y se descarga desde **Artifacts**.
