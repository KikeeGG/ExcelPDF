# Facturas a Excel

Lee facturas simplificadas en PDF (Hiboutik) y genera el Excel mensual de ventas.

## Abrir en IntelliJ
File > Open > selecciona la carpeta del repositorio (donde está el `pom.xml`). IntelliJ descargará las librerías solo.
Necesitas JDK 17 o superior.

## Ejecutar
Ejecuta la clase `com.horneando.facturas.App` (abre la ventana).

## Crear el .jar
En IntelliJ: pestaña Maven (derecha) > Lifecycle > `clean` y luego `package`.
Genera `target/facturas-excel-1.0.0.jar` (incluye las librerías). Prueba: `java -jar target/facturas-excel-1.0.0.jar`

## Crear el .exe (Windows, JDK 17 o superior)
Con el `.jar` ya generado, ejecuta `packaging\crear-exe.bat` (doble clic o desde la terminal del proyecto).
Crea la carpeta `dist\FacturasExcel` con `FacturasExcel.exe`, el logo y su propio Java incluido: no hace falta tener Java instalado.
Para repartirlo, comprime esa carpeta en un `.zip`.

## Crear un instalador (opcional)
Instala [WiX Toolset 3.14](https://github.com/wixtoolset/wix3/releases) (`wix314.exe`), reabre la terminal y ejecuta `packaging\crear-instalador.bat`.
Crea `dist\FacturasExcel-1.0.0.exe`: instala sin permisos de administrador, añade acceso directo en el Escritorio y en el menú Inicio, y las versiones futuras actualizan la anterior.

## Avisos
La ventana separa dos listas:
- **NO INCLUIDAS:** PDFs que no se han podido leer (IVA distinto de 21/10/0, abonos, facturas completas, totales que no cuadran, IDs repetidos).
- **REVISAR:** facturas que sí van al Excel pero tienen algo raro (importe negativo, IVA 0% sin curso reconocido, palabras de formación sin clasificar, Bizum con email, varias páginas) y huecos en la numeración o varios meses en el mismo lote.

## Reglas que aplica
- IVA: lee las líneas "Tipo general 21%", "Tipo reducido 10%" y "Tipo 0%" de cada factura.
- Canal: texto "Bizum dd/mm ..." = Bizum; "Pedido N email" = Stripe - Woocommerce; solo email = Stripe; nada de lo anterior = mostrador.
- Formación: "Suscripción" = Suscripción online; "Curso presencial" = Curso presencial; resto = "/".
- Valida que 21% + 10% + 0% = importe. Si no cuadra, avisa y no incluye esa factura.


> Proyecto de portfolio: todas las facturas y datos usados en las pruebas son inventados.
