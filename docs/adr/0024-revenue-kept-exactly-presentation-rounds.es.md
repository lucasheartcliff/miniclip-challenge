# ADR 0024: Los ingresos se guardan exactamente como se enviaron; redondear corresponde a la capa de presentación

[English](0024-revenue-kept-exactly-presentation-rounds.md) · [Português](0024-revenue-kept-exactly-presentation-rounds.pt-BR.md) · **Español**

- Estado: aceptado (reemplaza la parte "`DECIMAL(18,2)`" del [ADR 0012](0012-parquet-outputs-on-docker-volume.es.md))
- Issue: #13

## Contexto

El schema del desafío solo exige que el `purchase_value` de un evento `in-app-purchase` sea un número no negativo: no hay límite de decimales. El job de streaming lo leía como `DECIMAL(18,2)`. Probar ese job (una revisión de QA de las pruebas) mostró lo que eso hace con valores de más de dos decimales, que el schema acepta:

| Valor enviado | Ingresos escritos |
|---------------|-------------------|
| `0.999` | `1.00` (redondeado hacia arriba) |
| `0.005` | `0.01` |
| `12.345` | `12.35` |
| `12345678901234567.89`, `1e20` | `0.00`, mientras la compra seguía contándose |

El generator de este proyecto solo envía precios con dos decimales (0.99, 4.99, 9.99, 14.99, 19.99), así que el pipeline nunca produjo esos valores por sí mismo. Un producer real podría: una moneda con tres decimales (dinar de Kuwait o de Baréin), un precio después de impuestos o de una conversión, o un error de redondeo del lado de quien envía. El dueño decidió que el pipeline debe conservar los valores tal como son, y que redondear y formatear son responsabilidad de la capa de presentación, que no forma parte de este sistema (ni de Spark).

## Decisión

El pipeline conserva `purchase_value` con precisión completa y nunca lo redondea ni lo rechaza por su número de decimales.

- El normalizer ya conserva los decimales exactos: los árboles JSON se leen con `BigDecimal` (`EventJson`), así que un valor con muchos dígitos sale de `game-events-clean` como entró.
- El job de streaming lee cada valor como `DECIMAL(28,18)` (10 dígitos enteros, 18 decimales) y lo suma como `DECIMAL(38,18)` (20 dígitos enteros, 18 decimales). La columna Parquet `revenue` de `minute_global` y `minute_by_country` es, por lo tanto, `decimal(38,18)`. La entrada más estrecha deja a la suma 10 dígitos de margen: con 20 dígitos enteros en la entrada, dos valores grandes en el mismo minuto desbordan la suma, lo que falla en el modo ANSI de Spark y haría que el job volviera a fallar en el mismo offset en cada reinicio (una poison pill, señalada por la revisión automática de seguridad de este cambio).
- Quien lee los datasets recibe una escala fija de 18 (`7.000000000000000000`). Redondear al número de decimales de la moneda, y cualquier formato, lo hace quien presenta los datos.

## Consecuencias

- Los ingresos de un minuto son exactamente la suma de los valores de sus eventos, para valores dentro del rango representable.
- El tipo de la columna `revenue` cambió de `decimal(18,2)` a `decimal(38,18)`. Ningún lector de este repositorio depende del tipo anterior (las pruebas y el lector del E2E se actualizaron); un lector fuera de él debe actualizarse.
- Los datasets, por sí solos, ya no parecen dinero: un consumidor que muestre `revenue` tal cual mostrará 18 decimales. Es la división de responsabilidades prevista, y la capa de presentación debe hacerse para ello.
- No representable: un único valor con más de 10 dígitos enteros (diez mil millones), o con más de 18 decimales (del 19.º en adelante se redondean). Ese valor se lee como ausente, así que la compra se cuenta y sus ingresos quedan fuera; nada falla. No es un precio realista y se acepta como límite, dicho aquí para que nadie suponga lo contrario. Cabe una suma de hasta unas 10^10 compras del mayor valor aceptado.
- Una compra con un número muy grande de decimales sigue siendo un evento válido: nada va a `game-events-unknown` por ella.

## Alternativas consideradas

- **Mantener `DECIMAL(18,2)`** (el comportamiento anterior): redondea sin ningún aviso, contra la decisión del dueño y contra lo que afirma el ADR 0012 de que los ingresos son exactos.
- **Rechazar a `game-events-unknown` los valores con más de dos decimales**: seguro para la contabilidad, pero quita compras reales de los informes y fija los decimales de la moneda dentro del pipeline.
- **Unidades menores enteras** (centavos): necesita el exponente de la moneda, que los eventos no traen.
- **Double**: pierde la exactitud (0.1 + 0.2), lo que el ADR 0012 prohíbe.
- **Un `maximum` en `purchase_value` en el normalizer** (enviar los valores absurdos a `game-events-unknown`): acabaría con la incoherencia de una compra contada sin ingresos, pero agrega una regla de negocio al pipeline; queda como posible continuación.
- **Strings más una suma del lado de la presentación**: empuja la agregación, que es el trabajo de este sistema, al consumidor.
