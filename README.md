<p align="center">
  <img src="docs/screenshots/hero.png" alt="Financial Tracker: gastos, ingresos, tarjetas, préstamos y análisis en una app Android nativa" width="100%">
</p>

# Financial Tracker

**Financial Tracker** es una app Android para llevar tus finanzas personales sin cuentas ni servidores: registras gastos e
ingresos, controlas tarjetas de crédito, préstamos y lo que te deben, ves en qué se te va el dinero, fijas un **límite
de gastos mensual** y **proyectas tu ahorro** de los próximos 1, 3 o 6 meses. Funciona sin conexión (ni siquiera pide
acceso a internet) y tus datos se quedan en el teléfono, con backup manual en JSON.

Está hecha con Kotlin y Jetpack Compose (ver [Proyecto y stack](#proyecto-y-stack)). Las capturas de este documento
son de un emulador (Pixel 7a, Android 15) con datos de demostración ficticios.

## Qué puedes hacer

### Ver tu mes de un vistazo · *Inicio*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/inicio-oscuro.png" width="240" alt="Inicio: balance total, ahorro, deuda activa y uso del límite mensual"><br><sub><b>Tu situación</b><br>balance, ahorro, deuda y límite</sub></td>
    <td align="center"><img src="docs/screenshots/proximos-pagos.png" width="240" alt="Hoja de próximos pagos con cuotas, tarjetas y gastos recurrentes"><br><sub><b>Próximos pagos</b><br>los de los siguientes 30 días</sub></td>
    <td align="center"><img src="docs/screenshots/dia-de-sueldo.png" width="240" alt="Aviso «Día de Sueldo» para confirmar el depósito del sueldo"><br><sub><b>¡Día de Sueldo!</b><br>confírmalo con un toque</sub></td>
  </tr>
</table>
</div>

- **Balance total, ahorro y deuda activa.** El balance suma los saldos iniciales de tus cuentas y los ingresos, y resta los
  gastos; el ahorro se pinta en rojo cuando es negativo. **Toca el balance** para ver el saldo de cada cuenta. La deuda
  activa separa préstamos y tarjetas (incluido el saldo de una tarjeta sin cupo libre).
- **Límite de gastos mensual.** La tarjeta del mes muestra cuánto del límite llevas usado (barra verde, ámbar al llegar al
  90 % y roja al superarlo) y cuánto te queda o cuánto te pasaste. Si todavía no lo defines, la propia tarjeta te invita a
  hacerlo.
- **Próximos pagos** (la campana): cuotas de préstamos, pagos de tarjetas y gastos recurrentes de los próximos 30 días; el
  punto rojo avisa cuando algo vence en 3 días o menos.
- **¡Día de Sueldo!** Al llegar tu fecha de cobro la app pregunta si ya se acreditó y lo registra como ingreso en tu cuenta
  (o te lo vuelve a preguntar mañana).
- **Proyección del mes siguiente:** ahorro estimado (o déficit) con sus ingresos y gastos; al tocarla abre la
  [Proyección](#anticipar-tu-ahorro--proyección).
- Últimas transacciones con el ícono y el color de cada categoría; desliza hacia abajo para actualizar. Inicio se recarga
  solo al cambiar los datos y al volver a la app.
- *Experimental:* **resumen de fin de mes** (ver [Configuración](#ajustarla-a-tu-medida--configuración)).

### Registrar y encontrar gastos · *Gastos*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/gastos-lista.png" width="180" alt="Lista de gastos agrupada por día"><br><sub><b>Lista por día</b></sub></td>
    <td align="center"><img src="docs/screenshots/gastos-nuevo.png" width="180" alt="Formulario de nuevo gasto con el desglose de impuestos"><br><sub><b>Nuevo gasto</b><br>con desglose de impuestos</sub></td>
    <td align="center"><img src="docs/screenshots/gastos-filtros.png" width="180" alt="Hoja de filtros por fechas, método de pago y categorías"><br><sub><b>Filtros</b></sub></td>
    <td align="center"><img src="docs/screenshots/gastos-filtrado.png" width="180" alt="Lista filtrada con la franja de filtros activos"><br><sub><b>Filtros activos</b><br>se quitan con un toque</sub></td>
  </tr>
</table>
</div>

- **Lista agrupada por día** con categoría, cuenta o tarjeta y marcas de *recurrente* o *diferido*; arriba, el total gastado
  y el número de transacciones.
- **Alta y edición** con monto, categoría (chips con su color e ícono), detalle, método de pago (efectivo, débito o
  crédito), cuenta o tarjeta, fecha y hora. Admite gastos **recurrentes** (semanal, quincenal, mensual, un día concreto,
  bimestral o anual) y compras **diferidas** a varios meses con tarjeta.
- **Establecimiento** (supermercado, clínica…) que se guarda y se sugiere la próxima vez, ordenado por uso.
- **Impuesto o recargo propio** del pago: si el cobro trajo un valor extra, se registra junto al gasto.
- En el detalle: **«Excluir de estimaciones futuras»** para compras puntuales (laptop, emergencia) que no deben inflar
  la proyección, y en los recurrentes, **cuándo avisarte** (el mismo día, 1 o 3 días antes, una semana antes).
- **Motor de impuestos.** Si lo activas en Configuración, antes de guardar ves el desglose (comisión, IVA sobre la
  comisión e ISD) y el total que se va a debitar.
- Los errores aparecen junto a cada campo y la app valida el cupo de la tarjeta y el saldo de la cuenta.
- **Filtros** por rango de fechas, varias categorías y método de pago; una franja bajo el resumen muestra qué filtros están
  activos y los quita con un toque. Tocar un gasto abre su detalle para editarlo o eliminarlo.

### Cuentas, tarjetas e inversiones · *Ingresos*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/ingresos.png" width="250" alt="Sueldo configurado, cuentas bancarias y tarjetas de crédito"><br><sub><b>Sueldo, cuentas y tarjetas</b></sub></td>
    <td align="center"><img src="docs/screenshots/ingresos-inversiones.png" width="250" alt="Fondos de inversión e ingresos extra"><br><sub><b>Inversiones e ingresos extra</b></sub></td>
  </tr>
</table>
</div>

- **Sueldo** configurado: monto de cada pago, día de pago (o último día / último día hábil), recurrencia (mensual;
  quincenal = el 15 y el último día; semanal = cada viernes) y cuenta donde se deposita. Si es irregular, márcalo como
  **variable** y la proyección usará tu historial de cobros.
- **Cuentas bancarias** (ahorro o corriente) con su saldo actual: saldo inicial más ingresos, menos gastos.
- **Tarjetas de crédito** con el cupo disponible: la barra pasa de verde a ámbar (menos del 30 %) y a rojo (menos del 10 %),
  y la tarjeta se resalta cuando casi no queda cupo.
- **Fondos de inversión** con depósito mensual, meses restantes y progreso; el depósito mensual se registra como gasto.
- **Ingresos extra** con su detalle y la cuenta de destino. Pueden ser **recurrentes** (semanal, quincenal, mensual,
  bimestral o anual) y de **monto variable** (freelance, comisiones), o marcarse como **extraordinarios** (bono único) para
  dejarlos fuera de la proyección.

### Cuotas y compras a crédito · *Préstamos*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/prestamos.png" width="250" alt="Tarjetas con compras pendientes y préstamos con su progreso"><br><sub><b>Tarjetas y préstamos</b></sub></td>
    <td align="center"><img src="docs/screenshots/prestamo-detalle.png" width="250" alt="Detalle de un préstamo con el registro del pago de cuota"><br><sub><b>Pagar una cuota</b></sub></td>
  </tr>
</table>
</div>

- Las compras con tarjeta se **agrupan por tarjeta**: cuánto toca pagar en la próxima fecha, la deuda activa, el cupo
  disponible y el estado (*Al día*, *Próximo a vencer* o *Vencido*).
- Cada préstamo muestra la **entidad financiera**, las cuotas pagadas, el monto restante, el total con interés y el
  próximo pago.
- En cada tarjeta, las **cuotas mensuales**: cuánto pagas por mes sumando todas las compras diferidas y hasta cuándo, para
  planificar el flujo de caja.
- **Recordatorios a tu medida** en cada préstamo y tarjeta: el mismo día, 1 día, 3 días o 1 semana antes (varios o ninguno).
- **Registrar el pago de una cuota:** eliges la cuenta de origen y la app genera el gasto de la cuota (más las retenciones de
  impuestos, si están activas) y descuenta el saldo de la tarjeta.
- Una compra **diferida** con tarjeta crea sola su plan de cuotas.
- **Por cobrar:** el dinero que te deben. Registra un préstamo que hiciste (en cuotas mensuales pactadas) o una **cuenta
  dividida** (pagaste 120 entre 3 → te deben 80). Cada cobro entra como ingreso en la cuenta que elijas o en efectivo, la
  fecha pactada pasa al mes siguiente y el registro se cierra al cobrar todo.

### Entender tus gastos · *Análisis*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/analisis.png" width="240" alt="Resumen y gráfico de gastos en el tiempo"><br><sub><b>Gastos en el tiempo</b></sub></td>
    <td align="center"><img src="docs/screenshots/analisis-categorias.png" width="240" alt="Gráficos por categoría, método de pago y cuenta"><br><sub><b>Por categoría, pago y cuenta</b></sub></td>
    <td align="center"><img src="docs/screenshots/analisis-comparativa.png" width="240" alt="Comparativa mensual con su resultado"><br><sub><b>Comparativa mensual</b></sub></td>
  </tr>
</table>
</div>

- Tarjetas **Gastado**, **Ahorrado**, **Promedio diario** y **Tasa de ahorro**, cada una con un ⓘ que explica cómo se calcula.
- Vista **diaria** (30 días), **semanal** (12 semanas) o **mensual** (12 meses).
- **Límite de gastos mensual** (cuánto te queda o cuánto te pasaste), **Ingresos vs gastos** en el tiempo, **Dónde
  gastas** (dona por categoría), método de pago, gastos por cuenta, **¿Qué día gastas más?** y los establecimientos donde
  más gastas.
- **Comparativa mensual:** eliges dos meses y, si quieres, filtras por categoría, método de pago o fuente de ingresos; la
  app te dice si ahorraste o gastaste más.

### Anticipar tu ahorro · *Proyección*

Se abre desde la tarjeta de Inicio. Convierte tu historial en una previsión de **1, 3 o 6 meses**, calculada en el
teléfono sin enviar nada a ningún servidor.

- **Por mes:** ingresos estimados, gastos fijos, gastos variables estimados, **ahorro neto** y **% de ahorro**, con las
  categorías de mayor peso. Si un mes sale en **déficit**, se marca en alerta con el monto que falta y las 2 categorías
  que más pesan.
- **Tres tipos de movimiento:**
  - *Fijos:* gastos e ingresos recurrentes, sueldo, cuotas de préstamos y tarjetas y depósitos de inversión, en el mes
    exacto en que caen (un gasto semanal cuenta 5 veces en los meses con 5 semanas; un cobro el día 31 cae el último
    día del mes).
  - *Variables:* el resto de gastos, estimados por categoría con tus últimos 3 meses cerrados.
  - *Extraordinarios:* lo que marcaste para excluir; no cuenta.
- **Mes en curso** sin duplicar: lo gastado hasta hoy + los fijos que faltan + la parte de los variables que corresponde
  a los días restantes.
- **Nivel de confianza:** *Baja* (menos de 1 mes de historial: sólo lo fijo declarado, con aviso), *Media* (1–2 meses:
  promedio simple) o *Alta* (3 meses o más: ponderado 50/30/20 sin meses atípicos).
- **Gastos anuales** (seguros, matrículas): en su mes de cobro o prorrateados entre 12.
- **Estimado vs real:** al empezar cada mes se guarda lo estimado; al cerrarlo ves la desviación del ahorro (monto y %) y el
  error medio del gasto estimado.
- Sin ingreso declarado no se calcula el % de ahorro y la pantalla te lleva a configurarlo.

### Ajustarla a tu medida · *Configuración*

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/configuracion.png" width="180" alt="Pantalla de configuración"><br><sub><b>Preferencias</b></sub></td>
    <td align="center"><img src="docs/screenshots/configuracion-limite.png" width="180" alt="Hoja para fijar el límite de gastos mensual"><br><sub><b>Límite mensual</b></sub></td>
    <td align="center"><img src="docs/screenshots/configuracion-impuestos.png" width="180" alt="Motor de impuestos"><br><sub><b>Impuestos</b></sub></td>
    <td align="center"><img src="docs/screenshots/configuracion-reportes.png" width="180" alt="Generación de reportes en PDF o CSV"><br><sub><b>Reportes</b></sub></td>
  </tr>
</table>
</div>

- Tema **claro u oscuro**, nombre de la app y **moneda** (18 opciones; en el primer inicio se propone la de la región del
  dispositivo).
- **Límite de gastos mensual:** el tope que no quieres superar; te avisa al llegar al 90 % y cuando lo superas.
- **Motor de impuestos:** comisión, IVA e ISD configurables y dónde aplicarlos (préstamos, tarjetas, inversiones o
  categorías de gasto concretas).
- **Categorías propias** con nombre, color e ícono, y colores personalizables en las de serie.
- **Reportes** en PDF con gráficos o en CSV, por tipo de datos (ingresos, gastos o todo) y por período, listos para
  compartir.
- **Backup** en JSON (exportar e importar) y borrado total de los datos con confirmación.
- **Experimental:** funciones en prueba que se activan a mano. Hoy, el **resumen de fin de mes**: al cerrar cada mes
  muestra ingresos y gastos totales, las 3 categorías donde más gastaste, tus principales ingresos y lo pagado en
  préstamos y tarjetas, y lo **guarda como imagen** en la galería (Imágenes › Financial Tracker, Android 10+).

### Widgets y avisos

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/widget.png" width="340" alt="Widget «Resumen financiero» en la pantalla de inicio de Android"><br><sub><b>Widget «Resumen financiero»</b> (4×2)</sub></td>
  </tr>
</table>
</div>

Cinco widgets, cada uno con transparencia del fondo configurable (mantener pulsado › Configurar):

- **Resumen financiero** (4×2, se reduce a 3×2): balance total, ingresos y gastos del mes y próximo pago. Estirado en alto
  añade las categorías con más gasto, los últimos 7 días frente a los 7 anteriores y una gráfica diaria.
- **Accesos rápidos** (2×1): botones *Gasto* e *Ingreso* que abren el formulario directamente.
- **Próximos pagos** (3×2): el pago más cercano en grande y el siguiente debajo.
- **Métrica** (2×2): una cifra a elegir: límite de gastos, gasto de la semana, ahorro del mes, balance, deuda activa o
  próximo pago.
- **Mapa de gastos** (3×2): los últimos 30 días como el recuadro de commits de GitHub (más intenso = más gasto), con el día
  de más y de menos gasto y los días sin gastar.

**Notificaciones locales:** recordatorios de pago a las 09:00 (por defecto el día anterior o el mismo día; en cada pago
puedes elegir varios avisos o ninguno), y al tocar uno se abre el detalle de ese pago. Además, una alerta cuando el gasto
del mes llega al 90 % de tu límite o lo supera.

### Tema claro

<div align="center">
<table>
  <tr>
    <td align="center"><img src="docs/screenshots/inicio-claro.png" width="180" alt="Inicio en tema claro"><br><sub><b>Inicio</b></sub></td>
    <td align="center"><img src="docs/screenshots/gastos-claro.png" width="180" alt="Gastos en tema claro"><br><sub><b>Gastos</b></sub></td>
    <td align="center"><img src="docs/screenshots/prestamos-claro.png" width="180" alt="Préstamos en tema claro"><br><sub><b>Préstamos</b></sub></td>
    <td align="center"><img src="docs/screenshots/analisis-claro.png" width="180" alt="Análisis en tema claro"><br><sub><b>Análisis</b></sub></td>
  </tr>
</table>
</div>

La paleta de los dos temas se comprueba con pruebas automáticas de contraste (WCAG AA); ver [Usabilidad](#usabilidad-heurísticas-de-nielsen).

## Proyecto y stack

Proyecto Android nativo que se abre y compila con Android Studio. Es el traslado 1:1 de la antigua app
Expo / React Native, que ya se eliminó del repositorio (sigue disponible en el historial de git, p. ej. en el
commit `2fb0d12` o en la rama `main`).

- Paquete: `com.mixagames666.trackerrntemp` (el mismo que la app React Native).
- `minSdk` 24 · `compileSdk`/`targetSdk` 35 · Kotlin 2.0.21 · AGP 8.6.1 · Gradle 8.8 · Compose BOM 2024.12.01.
- Sin Hilt ni Room: inyección manual (`AppContainer`) y datos en documentos JSON (ver [Datos](#datos)).

## Resumen de funciones

Todo lo que hace la app React Native, con los mismos textos en español, validaciones y mensajes:

| Área | Contenido |
|---|---|
| Navegación | 5 pestañas (Inicio, Gastos, Ingresos, Préstamos, Análisis) + Configuración y Proyección apiladas, tema claro/oscuro, splash animado, toasts, hojas inferiores arrastrables, pull-to-refresh, recarga al enfocar y al volver a la app |
| Inicio | balance (toca para ver cuentas), ahorro, deuda activa (préstamos + tarjetas), límite mensual, próximos pagos, «Día de sueldo», tarjeta de proyección, resumen de fin de mes (experimental) |
| Gastos | alta/edición/borrado, filtros (fechas, categorías, método), recurrentes (semanal / quincenal / mensual / día / bimestral / anual), diferidos, establecimiento con sugerencias, recargo propio, motor de impuestos, extraordinarios, avisos por recurrente, validaciones de cupo/saldo/balance, compras con tarjeta ↔ préstamo ↔ saldo de tarjeta |
| Ingresos | sueldo (mensual / quincenal / semanal, fijo o variable, aviso «Día de sueldo»), cuentas, tarjetas de crédito, fondos de inversión (depósito mensual → gasto), ingresos extra (recurrentes, variables o extraordinarios) |
| Préstamos | entidad financiera, cuotas, pago de cuota (genera gasto y baja el saldo de la tarjeta), tarjetas agrupadas por ciclo de corte con plan de cuotas mensuales, avisos por pago, **por cobrar** (cuotas o cuenta dividida) |
| Análisis | KPIs, límite mensual, ingresos vs gastos, dona por categoría, método de pago, cuentas, día de la semana, establecimientos, comparativa mensual con filtros |
| Proyección | 1 / 3 / 6 meses, fijos + variables + extraordinarios, confianza baja/media/alta, mes en curso sin duplicar, déficit con categorías, anuales prorrateables, estimado vs real (snapshot mensual + MAPE) |
| Configuración | tema, nombre, moneda (18 + detección por región), límite de gastos mensual, impuestos, categorías propias (nombre, color, ícono), reportes PDF/CSV, backup JSON (exportar/importar), borrar todo, funciones experimentales |
| Plataforma | notificaciones locales (recordatorios de pago configurables que abren el pago + alerta de presupuesto 90 %/100 %), 5 widgets (resumen, accesos rápidos, próximos pagos, métrica, mapa de gastos) con transparencia configurable |

## Abrir y compilar

Requisitos: **Android Studio Koala (2024.1.2) o posterior**, JDK 17+ (el JBR que trae el IDE sirve) y el SDK de
Android 35 (platform + build-tools).

1. *File → Open* y elegir la raíz del repositorio.
2. Dejar que Gradle sincronice (Android Studio crea `local.properties` con `sdk.dir`; no se versiona).
3. *Run ▶* sobre un emulador o dispositivo (API 24 o superior).

Desde la terminal, en la raíz del repositorio:

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # pruebas JVM (vectores dorados + utilidades)
./gradlew lintDebug
./gradlew assembleRelease      # APK sin firmar (ver "Publicar")
```

En Linux/macOS (o en CI) el wrapper necesita permiso de ejecución: `chmod +x gradlew` (si el proyecto se versionó
desde Windows, `git update-index --chmod=+x gradlew` lo deja guardado en el repositorio).

**Windows y rutas largas.** Si el repositorio está en una ruta larga y `LongPathsEnabled` está en 0, Gradle
falla al escribir en `build/`. Define `ANDROID_KOTLIN_BUILD_ROOT` con una carpeta corta (p. ej. `C:\tgb`) y el
`build.gradle.kts` raíz redirigirá allí todas las salidas (el APK queda en `C:\tgb\app\outputs\apk\debug`).
En otros sistemas no hace falta.

El build *debug* usa el sufijo `.debug` (`com.mixagames666.trackerrntemp.debug`) y la etiqueta
«Financial Tracker (Kotlin)», así convive con la app React Native instalada.

## Mapa React Native → Kotlin

Raíz del código: `app/src/main/java/com/mixagames666/trackerrntemp/`.

| React Native | Kotlin |
|---|---|
| `index.ts`, `App.tsx` | `MainActivity`, `TrackerApp` (Application), `AppContainer` (dependencias), `ui/AppRoot` (init de moneda/categorías/préstamos legacy, splash animado, sincronización al volver a primer plano) |
| `src/types/index.ts` | `data/Models.kt` (`@Serializable`, mismos campos opcionales que los JSON) |
| `src/db/storage.ts` | `data/JsonStore`, `data/Repositories`, `data/Aggregates`, `data/Backup`, `data/BackupFiles` |
| `utils/formatters.ts`, `currency.ts` | `util/Formatters`, `util/Currency`, `util/JsCompat` (semántica de JavaScript), `util/Time` |
| `utils/cardPurchases.ts`, `paymentReminders.ts`, `dataSync.ts` | `domain/CardPurchases`, `domain/PaymentReminders`, `domain/DataSync` |
| lógica dentro de las pantallas (guardar gasto, pagar cuota, análisis…) | `domain/Services` (gastos, préstamos, tarjetas, inversiones), `domain/Dashboard`, `domain/Analytics` |
| `utils/localNotifications.ts`, `hooks/useNotifications.ts` | `notifications/PaymentNotifications`, `notifications/ReminderWorker` |
| `utils/reportGenerator.ts` | `reports/ReportGenerator` (rango, CSV), `reports/PdfReport` (PDF), `reports/ShareFile` |
| `src/widgets/*` | `widget/SummaryWidget` (Jetpack Glance) + `res/xml/summary_widget_info.xml` |
| `theme/colors.ts`, `ThemeContext.tsx` | `ui/theme/Colors`, `Theme`, `ThemeController` |
| `components/*` | `ui/components/*` (`BottomSheet`, `Button`, `Card`, `Chip`, `ProgressBar`, `AppTextField`, `DatePickerSheet`, `CurrencyPicker`, `WelcomeSheet`, `ActionFeedback`) + `Ionicon`, `AlertHost` (≙ `Alert.alert`), `AutoSizeText` (≙ `adjustsFontSizeToFit`) |
| `navigation/*` | `ui/navigation/AppNavigation` |
| `screens/*Screen.tsx` | `ui/screens/<x>/<X>Screen` + `<X>ViewModel`; gráficos en `ui/charts` |
| *(sin equivalente: sólo en la versión nativa)* | `domain/Projection` + `domain/Recurrence` (proyección), `domain/Receivables` + `ui/screens/loans/ReceivablesSection` (por cobrar), `domain/MonthlyRecap` + `ui/components/MonthlyRecapSheet` (resumen de fin de mes), `ui/components/ReminderPicker`, `ui/screens/projection/*`, widgets `QuickActions`, `UpcomingPayment`, `Metric` y `Heatmap` |

## Datos

- Cada colección es un archivo `files/stores/<nombre>.json` con un arreglo, igual que cada clave
  `@tracker_gastos_<nombre>` de AsyncStorage. Mismos nombres de campo, mismos ids y misma semántica
  (`add`, `update` con fusión, `getByDateRange`…). Las escrituras son atómicas (archivo temporal + rename) y cada
  colección tiene su propio candado.
- **El backup JSON es idéntico** al de la app React Native (`_exportDate` + una clave por colección): un backup
  exportado en una versión se importa en la otra.
- **Colecciones propias de la versión nativa** (`receivables`, `projectionSnapshots`): el backup las incluye sólo si
  tienen datos, así sigue siendo igual al original para quien no las usa. Los campos nuevos de los registros
  (`isExtraordinary`, `reminderDays`, `establishment`, `isVariable`…) son opcionales: los datos viejos cargan igual.
- Los ajustes de cada widget (transparencia, métrica) van en `SharedPreferences`; los recordatorios programados, en
  WorkManager; las imágenes del resumen mensual, en la galería (MediaStore). Saldos, totales y proyecciones no se
  guardan: se recalculan cada vez.
- **Migración desde la app React Native.** Si esta versión se instala *sobre* la de React Native (mismo paquete y
  misma firma), `LegacyAsyncStorageImporter` copia una sola vez las colecciones de `databases/RKStorage`
  (la base SQLite de AsyncStorage) al primer arranque, antes de leer o escribir nada. Nunca pisa datos ya
  guardados por esta app. El receptor del widget se llama `Resumen` como en React Native, de modo que el
  widget ya colocado en la pantalla de inicio sigue funcionando.

## Cómo se comprobó la paridad

Los vectores dorados de `app/src/test/resources/golden/*.json` se generaron ejecutando la lógica **original**
en TypeScript (`formatters`, `cardPurchases`, `paymentReminders`, `storage`, `reportGenerator`, `currency`) con
*stubs* de AsyncStorage y de los módulos `expo-*`, reloj congelado (2026-11-17 12:00, `America/Guayaquil`) e ids
normalizados. Son 18 escenarios (compras a crédito diferidas, cambio de monto/tarjeta/método, impuestos, pago de
todas las cuotas, vinculación legacy, próximos pagos, agregados, dashboard y aviso de sueldo, análisis en
martes/domingo/enero, CSV y modelo del PDF, categorías y ajustes, round-trip del backup…). Los tests de Kotlin
(`golden/GoldenTest`) repiten cada escenario con el código portado y exigen el mismo resultado en cada paso y el
mismo estado final de las colecciones.

```bash
./gradlew testDebugUnitTest
```

> La herramienta que generaba los vectores (`tools/golden/`) dependía del código TypeScript y se eliminó junto con
> él; los `.json` ya generados se conservan y siguen siendo la referencia de las pruebas.

La semántica de JavaScript que el resto del código necesita (`toFixed`, `parseFloat`, `Math.round`, número→texto,
desborde de fechas) también se compara contra Node en el escenario `js-and-formatters`. Aparte hay pruebas del
almacén JSON y de los serializadores tolerantes (tipos distintos, archivo corrupto, altas concurrentes, registros
ilegibles que se conservan al guardar) y del importador de AsyncStorage.


## Quirks del original que se conservan

Se portaron tal cual para no cambiar el comportamiento; quedan listados por si quieres corregir alguno más adelante.

- El atajo «Hace 1 mes» del selector de fecha (y los meses de Análisis) resta un mes con el desborde de `Date` de JavaScript: `setMonth(-1)` un día 31 cae el 3 del mes siguiente.
- La semana de Análisis empieza en domingo (`getDay()`).
- El período 2 de la comparativa de Análisis vale por defecto el mes anterior, pero en enero se queda en enero (`Math.max(1, mes)`) en vez de saltar a diciembre.
- El tema por defecto es oscuro aunque el sistema esté en claro; un ajuste `system` deja el tema claro hasta que cambie el esquema del sistema.
- `clearAllData` vacía todas las colecciones menos los ajustes, categorías incluidas, hasta el siguiente arranque (que vuelve a sembrarlas).
- `formatDate` y `formatDateShort` usan siempre `es-EC`, aunque se cambie la moneda/región.
- `update()` de un id inexistente lanza una excepción, como en `storage.ts`.

## Lo que no se porta

- Código muerto del original: `BarChart`/`barData`/`barIncomeAcc`/`chartConfig` de Análisis (se calculan pero nunca se dibujan), `spacing`/`radius`, `SalaryRepo.get/delete`, `ExpenseRepo.getByCategory`.
- Los apaños de `react-native-chart-kit` (`forceVariation`: con datos planos el original dibuja un punto de 1,00 en el último día; valor centinela `0.01` en las barras) — con gráficos propios no hacen falta.

## Publicar

No hay *keystore* en el repositorio. Para **actualizar** una instalación de la app React Native hay que firmar con la
misma clave (EAS la guarda: `eas credentials` permite descargarla):

1. Crea `keystore.properties` (fuera del control de versiones) y añade un `signingConfigs.release` en
   `app/build.gradle.kts`, o usa *Build → Generate Signed Bundle / APK* en Android Studio.
2. Sube `versionCode` por encima del último publicado.
3. `isMinifyEnabled` está en `false`; si lo activas, `app/proguard-rules.pro` ya conserva lo necesario y
   `kotlinx.serialization`, WorkManager y Glance publican sus propias reglas.