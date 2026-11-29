# ADR 0028: Documentación en inglés, portugués y español

[English](0028-documentation-in-three-languages.md) · [Português](0028-documentation-in-three-languages.pt-BR.md) · **Español**

- Estado: aceptado
- Issue: #54, #55, #56, #57

## Contexto

Todos los documentos del repositorio estaban escritos solo en inglés. El dueño del proyecto pidió que toda la documentación exista en inglés, portugués de Brasil y español, para que quienes evalúan puedan leerla en el idioma que prefieran. Los videos de demostración quedan fuera: sus subtítulos siguen en inglés.

## Decisión

- Cada documento del proyecto tiene dos traducciones al lado, con un sufijo de idioma: `README.md`, `README.pt-BR.md`, `README.es.md`. Esto cubre los README de la raíz y de los módulos, `Requirements.md`, todo `docs/` y los ADR.
- El inglés sigue siendo la fuente de verdad. Un cambio en un documento actualiza sus tres versiones en el mismo commit.
- Cada versión empieza, debajo del título, con una línea que enlaza los tres idiomas. Los enlaces dentro de una traducción apuntan al mismo idioma; las anclas siguen los títulos traducidos.
- Los ids (`REQ-*`, `UT-*`, números de ADR), el código, los comandos, los nombres de campos y de tópicos y los mensajes literales (líneas de log, errores) nunca se traducen, para que se puedan buscar en cualquier versión.
- No se traducen: `AGENTS.md` y `CLAUDE.md` (instrucciones para agentes y herramientas), la plantilla de issue, los informes HTML generados, el enunciado y los schemas del desafío, y los subtítulos de los videos de demostración.
- `scripts/CheckDocs.java` falla cuando un documento en inglés no tiene traducción o cuando una traducción no tiene original en inglés. Las comprobaciones de ids y de trazabilidad siguen leyendo los archivos en inglés.

## Consecuencias

- Quien lee puede usar la documentación en tres idiomas.
- Cada cambio de documentación cuesta tres ediciones. Una traducción puede alejarse del texto en inglés en el contenido aunque CheckDocs pase, porque solo se comprueban la presencia de los archivos y los enlaces; la revisión es lo que detecta una frase desactualizada.
- El número de archivos Markdown se triplica (de 49 a 147, más este ADR).

## Alternativas consideradas

- **Una carpeta por idioma** (`docs/pt-BR/...`): mantiene junto cada idioma, pero los enlaces relativos entre el código y los documentos serían distintos por idioma, y los README de los módulos saldrían de sus módulos.
- **Traducir solo el camino de lectura del evaluador**: menos que mantener, pero el dueño pidió toda la documentación.
- **Traducción automática al leer** (un navegador o un servicio): nada que mantener, pero sin control sobre los términos, los ids y el código, que deben quedar iguales.
