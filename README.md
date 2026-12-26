# Lector Domis

App Android (para el Redmi) que lee la lista de **Disponibles** de Mensajeros Urbanos (app del conductor) y la muestra en [Mapa Domis](https://juancromo.github.io/mapa-domis/), sin pasar capturas.

## Qué hace y qué no hace

- **Lee** el texto que se ve en pantalla en Mensajeros Urbanos (y en ninguna otra app) con un servicio de accesibilidad de solo lectura.
- Cuando ve una lista con direcciones y precios, la guarda **en el celular** y muestra una notificación: «Unos N pedidos leídos». Al tocarla se abre el mapa con esos pedidos.
- Si deslizas la lista, junta lo que va apareciendo abajo.
- **No toca nada** en Mensajeros Urbanos: no acepta, no rechaza, no desliza. Aceptar un pedido siempre es un toque tuyo.
- El botón «📲 Tomar en Mensajeros» del mapa solo abre la app de Mensajeros Urbanos.

Leer la pantalla de otra app puede ir contra las reglas de Mensajeros Urbanos. Solo leer, sin tocar, es lo menos riesgoso, pero el riesgo no es cero.

## Instalar

1. En el celular abre (sin iniciar sesión, si el repositorio es público) <https://github.com/JuanCRoMo/lector-domis/releases/latest/download/LectorDomis.apk> y descárgala.
2. Abre el archivo descargado. Si el celular dice que no deja instalar apps de esa fuente, toca **Ajustes** y activa **Permitir desde esta fuente** para el navegador. Vuelve e instala.
3. Si Google Play Protect avisa de una app desconocida, toca **Más detalles → Instalar de todas formas**.

## Activar el lector

1. Abre Lector Domis y toca el aviso amarillo, o ⚙ → «Activar el lector».
2. Toca **Ir a Accesibilidad** → busca Lector Domis (en Xiaomi suele estar en «Apps descargadas») → actívalo.
3. Si sale en gris o dice **Ajuste restringido** (Android 13 o más): en Lector Domis toca **Permitir ajustes restringidos**, luego ⋮ arriba a la derecha → «Permitir ajustes restringidos». Vuelve a Accesibilidad y actívalo.
4. En Xiaomi, para que no se apague solo: Ajustes → Apps → Lector Domis → Ahorro de batería → **Sin restricciones**.

## Si no lee bien

⚙ → «Ver el texto que leyó» → **Copiar**, y pega ese texto en el chat para ajustar el lector.

## Cómo se compila

GitHub Actions compila el APK en cada cambio y lo publica en Releases. La llave de firma no está en el código: se guarda en la caché privada de Actions del repositorio.
