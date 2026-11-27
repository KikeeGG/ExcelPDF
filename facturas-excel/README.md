# Facturas a Excel

Lee facturas simplificadas en PDF (Hiboutik) y genera el Excel mensual de ventas.

## Abrir en IntelliJ
File > Open > selecciona la carpeta `facturas-excel` (el `pom.xml`). IntelliJ descargará las librerías solo.
Necesitas JDK 17 o superior.

## Ejecutar
Ejecuta la clase `com.horneando.facturas.App` (abre la ventana).

## Crear el .jar
    mvn clean package
Genera `target/facturas-excel-1.0.0.jar` (incluye las librerías). Prueba: `java -jar target/facturas-excel-1.0.0.jar`

## Crear el .exe (en Windows, con JDK 17+; para --type exe hace falta WiX Toolset 3.x o superior)
    jpackage --type app-image --name FacturasExcel --input target ^
      --main-jar facturas-excel-1.0.0.jar --main-class com.horneando.facturas.App --win-console
Usa `--type exe` en lugar de `app-image` si quieres un instalador. Sin `--win-console` no abre consola negra.

## Reglas que aplica
- IVA: lee las líneas "Tipo general 21%", "Tipo reducido 10%" y "Tipo 0%" de cada factura.
- Canal: texto "Bizum dd/mm ..." = Bizum; "Pedido N email" = Stripe - Woocommerce; solo email = Stripe; nada de lo anterior = mostrador.
- Formación: "Suscripción" = Suscripción online; "Curso presencial" = Curso presencial; resto = "/".
- Valida que 21% + 10% + 0% = importe. Si no cuadra, avisa y no incluye esa factura.
