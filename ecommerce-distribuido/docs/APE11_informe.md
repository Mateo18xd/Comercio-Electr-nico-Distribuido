# APE 11 – Tolerancia a Fallas Bizantinas (BFT) en el e-commerce distribuido

**Asignatura:** Sistemas Distribuidos
**Integrantes:** _(completar)_
**Fecha:** 08/12/2026

- **Repositorio Git (rama `ape11-bft`):** https://github.com/Mateo18xd/Comercio-Electr-nico-Distribuido/tree/ape11-bft
- **Video de demostración:** _(pegar aquí el enlace del video)_

---

## 1. Objetivo

Simular un consenso con fallas bizantinas sobre el e-commerce distribuido.
La decisión que se vota es **"Aprobar Transacción"**. Se busca comprobar en la
práctica la condición **N ≥ 3f + 1**: el número de nodos N y el número de nodos
bizantinos f que el sistema puede tolerar.

## 2. Escenario

El sistema está formado por microservicios Spring Boot 3.3 (Java 21), un API Gateway
(Spring Cloud Gateway), RabbitMQ, PostgreSQL y un frontend React.

| Servicio | Puerto | Papel en la práctica |
|---|---|---|
| api-gateway | 8080 | Punto de entrada; enruta `/ordenes/**` a ms-ordenes |
| ms-catalogo | 8081 | Nodo votante (honesto) |
| ms-ordenes | 8082 | **Coordinador fijo** y nodo votante (honesto) |
| ms-carrito | 8083 | Nodo votante (bizantino cuando f ≥ 1) |
| ms-notificaciones | 8084 | Nodo votante (bizantino cuando f = 2) |
| ms-usuarios | 8085 | Solo aparece como nodo simulado en el caso N = 7 |
| frontend | 5173 | Tienda web ("Mis órdenes") |

**Aclaraciones importantes:**

- **Los votos se simulan dentro de ms-ordenes.** Los demás microservicios no votan
  por red. El controlador `ConsensoBftController` crea en memoria los mensajes que
  cada nodo enviaría a los demás. No modifica órdenes, stock, bases de datos ni
  colas de RabbitMQ.
- **El coordinador es fijo (ms-ordenes) y se asume honesto.** No se ejecuta el
  algoritmo Bully en esta práctica.
- Con N = 7 se usan los nodos Catálogo, Carrito, Notificaciones, Usuarios,
  Gateway, Catálogo-2 y Órdenes. Son nombres de nodos simulados, no instancias
  reales adicionales.
- La simulación usa una semilla fija (`new Random(11)`). Por eso los resultados se
  pueden repetir: la misma URL siempre devuelve los mismos votos.

## 3. Metodología

### Parte 1: Preparación del entorno

1. Se levantaron PostgreSQL, RabbitMQ, MailHog, ms-catalogo, ms-carrito,
   ms-usuarios, ms-notificaciones, el gateway y el frontend.
2. Se hizo un fork del repositorio original en la cuenta Mateo18xd y se creó la rama `ape11-bft` desde el commit `d05506f`.
3. Se copió `ConsensoBftController.java` al paquete
   `com.ecommerce.ordenes.controller` de ms-ordenes. Solo se cambió la línea
   `package`; la lógica no se modificó.
4. Se verificó que las rutas `/ordenes/bft/panel` y `/ordenes/bft/simular` no
   chocan con `OrdenController`. Ese controlador solo atiende `POST /ordenes` y
   `GET /ordenes`. Tampoco hay Spring Security ni filtros que las bloqueen. El
   gateway ya enruta `Path=/ordenes/**` hacia ms-ordenes, así que no hizo falta
   cambiar su configuración.
5. Se ejecutó ms-ordenes en el contenedor Docker `ms-ordenes-fork`. Usa la misma
   imagen (`maven:3.9-eclipse-temurin-21`), red, variables de entorno y alias de
   red (`ordenes`) que el contenedor original. Monta el código del fork, rama
   `ape11-bft`, y publica el puerto 8082. El servicio compiló y arrancó
   correctamente.

> **[Figura 1]** Terminal de ms-ordenes mostrando `Started OrdenesApplication`.

> **[Figura 2]** Página "Mis órdenes" del frontend con una orden en estado **Confirmada**.

### Parte 2: Consenso simple con 4 nodos (0 bizantinos)

- Nodos: Catálogo, Carrito, Notificaciones y Órdenes (coordinador).
- Cada nodo envía su voto (SI/NO) a todos los nodos honestos.
- Cada nodo honesto cuenta los SI y NO que recibió y decide con un **quórum**:
  - `quorum = N − ⌊(N − 1) / 3⌋` (con N = 3f + 1 equivale a 2f + 1).
  - N = 4 → quórum 3; N = 7 → quórum 5.
  - Si `SI ≥ quórum` decide **APROBADA**; si `NO ≥ quórum`, **RECHAZADA**; si no,
    **SIN DECISIÓN**.
- Hay **consenso** en la ronda si todos los nodos honestos llegan a la misma
  decisión y esa decisión no es "SIN DECISIÓN".

> **[Figura 3]** Panel con **0 bizantinos**.

### Parte 3: Nodos bizantinos (Carrito y Notificaciones)

Un nodo bizantino envía votos distintos a distintos receptores. En el código, cada
bizantino elige votos al azar para cada nodo honesto. Después fuerza un **SI** a un
nodo honesto y un **NO** a otro, de modo que siempre se contradice. Los nodos
honestos siempre votan SI. Cada ronda registra los votos recibidos por cada nodo
honesto, su decisión, la decisión final y las inconsistencias (qué envió cada
bizantino a cada nodo).

> **[Figura 4]** Código del bloque `if (bizantino)` en `ConsensoBftController.java` (líneas 62–71).

Se ejecutaron 5 rondas con 2 bizantinos (`n=4&f=2&rondas=5`).

> **[Figura 5]** Panel con **2 bizantinos**, ronda 1.

> **[Figura 6]** Panel con **2 bizantinos**, rondas 2 a 5.

> **[Figura 7]** Panel con **1 bizantino**.

### Parte 4: Comparación y análisis de N ≥ 3f + 1

Se ejecutaron 100 rondas para cada caso: N = 4 con f = 0, 1 y 2, y N = 7 con f = 2.
Las pruebas se hicieron **a través del gateway** (puerto 8080):

```
http://localhost:8080/ordenes/bft/simular?n=4&f=0&rondas=100
http://localhost:8080/ordenes/bft/simular?n=4&f=1&rondas=100
http://localhost:8080/ordenes/bft/simular?n=4&f=2&rondas=100
http://localhost:8080/ordenes/bft/simular?n=7&f=2&rondas=100
```

> **[Figura 8]** Panel, botón **Comparar**.

## 4. Resultados

Todos los datos son los obtenidos realmente desde el gateway el 08/12/2026.

### 4.1 Cinco rondas con 2 bizantinos (N = 4, f = 2, quórum = 3)

Nodos honestos (receptores): Catálogo y Órdenes. Bizantinos: Carrito y Notificaciones.

| Ronda | Nodo honesto | Voto Catálogo | Voto Carrito | Voto Notificaciones | Voto Órdenes | SI / NO | Decisión del nodo |
|---|---|---|---|---|---|---|---|
| 1 | Catálogo | SI | **NO** | **NO** | SI | 2 / 2 | SIN DECISIÓN |
| 1 | Órdenes | SI | **SI** | **SI** | SI | 4 / 0 | APROBADA |
| 2 | Catálogo | SI | **NO** | **SI** | SI | 3 / 1 | APROBADA |
| 2 | Órdenes | SI | **SI** | **NO** | SI | 3 / 1 | APROBADA |
| 3 | Catálogo | SI | **SI** | **NO** | SI | 3 / 1 | APROBADA |
| 3 | Órdenes | SI | **NO** | **SI** | SI | 3 / 1 | APROBADA |
| 4 | Catálogo | SI | **NO** | **SI** | SI | 3 / 1 | APROBADA |
| 4 | Órdenes | SI | **SI** | **NO** | SI | 3 / 1 | APROBADA |
| 5 | Catálogo | SI | **NO** | **SI** | SI | 3 / 1 | APROBADA |
| 5 | Órdenes | SI | **SI** | **NO** | SI | 3 / 1 | APROBADA |

| Ronda | Inconsistencias registradas | Decisión final |
|---|---|---|
| 1 | Carrito envió {Catálogo=NO, Órdenes=SI}; Notificaciones envió {Catálogo=NO, Órdenes=SI} | **SIN CONSENSO** |
| 2 | Carrito envió {Catálogo=NO, Órdenes=SI}; Notificaciones envió {Catálogo=SI, Órdenes=NO} | APROBADA |
| 3 | Carrito envió {Catálogo=SI, Órdenes=NO}; Notificaciones envió {Catálogo=NO, Órdenes=SI} | APROBADA |
| 4 | Carrito envió {Catálogo=NO, Órdenes=SI}; Notificaciones envió {Catálogo=SI, Órdenes=NO} | APROBADA |
| 5 | Carrito envió {Catálogo=NO, Órdenes=SI}; Notificaciones envió {Catálogo=SI, Órdenes=NO} | APROBADA |

En estas 5 rondas hubo consenso en 4 (80 %). En la ronda 1 los dos bizantinos
enviaron NO a Catálogo y SI a Órdenes. Órdenes aprobó la transacción, pero Catálogo
quedó empatado 2/2 y no pudo decidir: los nodos honestos no coinciden. En las demás
rondas los bizantinos se "cancelaron" entre sí y cada honesto recibió 3 SI.

### 4.2 Cinco rondas con 1 bizantino (N = 4, f = 1)

| Ronda | Inconsistencia (Carrito envió) | SI/NO en Catálogo | SI/NO en Notificaciones | SI/NO en Órdenes | Decisión final |
|---|---|---|---|---|---|
| 1 | Catálogo=NO, Notificaciones=NO, Órdenes=SI | 3 / 1 | 3 / 1 | 4 / 0 | APROBADA |
| 2 | Catálogo=SI, Notificaciones=SI, Órdenes=NO | 4 / 0 | 4 / 0 | 3 / 1 | APROBADA |
| 3 | Catálogo=SI, Notificaciones=NO, Órdenes=SI | 4 / 0 | 3 / 1 | 4 / 0 | APROBADA |
| 4 | Catálogo=NO, Notificaciones=SI, Órdenes=SI | 3 / 1 | 4 / 0 | 4 / 0 | APROBADA |
| 5 | Catálogo=NO, Notificaciones=NO, Órdenes=SI | 3 / 1 | 3 / 1 | 4 / 0 | APROBADA |

Con 0 bizantinos las 5 rondas fueron APROBADA con 4/0 votos en cada nodo y sin
inconsistencias.

### 4.3 Tabla comparativa (100 rondas por caso)

| N | f | 3f + 1 | ¿N ≥ 3f + 1? | Quórum | Rondas con consenso | Decisiones finales |
|---|---|---|---|---|---|---|
| 4 | 0 | 1 | Cumple | 3 | **100 %** (100/100) | 100 APROBADA |
| 4 | 1 | 4 | Cumple | 3 | **100 %** (100/100) | 100 APROBADA |
| 4 | 2 | 7 | **No cumple** | 3 | **55 %** (55/100) | 55 APROBADA, 45 SIN CONSENSO |
| 7 | 2 | 7 | Cumple | 5 | **100 %** (100/100) | 100 APROBADA |

Los resultados coinciden con los esperados (100 %, 100 %, 55 % y 100 %).

### 4.4 Análisis

- **N = 4, f = 1:** hay 3 nodos honestos que siempre votan SI. Cada honesto recibe
  al menos 3 SI, que es el quórum, así que decide APROBADA aunque el bizantino le
  envíe NO. El bizantino no puede romper el acuerdo.
- **N = 4, f = 2:** solo quedan 2 honestos, que aportan 2 SI. Para llegar al quórum
  de 3, cada honesto depende de que algún bizantino le envíe SI. Como los
  bizantinos mandan SI a unos y NO a otros, en el 45 % de las rondas un nodo
  honesto aprobó y el otro quedó sin decisión. No se cumple N ≥ 3f + 1 (4 < 7).
- **N = 7, f = 2:** hay 5 honestos y el quórum es 5. Los honestos solos alcanzan el
  quórum. En las 100 rondas cada nodo honesto recibió 7/0, 6/1 o 5/2 votos SI/NO
  y siempre aprobó. Se cumple 7 ≥ 3·2 + 1.
- En esta simulación los honestos votan siempre SI. Por eso el fallo con f = 2
  aparece como "aprobado en un nodo / sin decisión en otro" y no como una
  aprobación frente a un rechazo. Aun así, es una pérdida de acuerdo entre nodos
  honestos, que es justo lo que BFT debe evitar.

## 5. Preguntas de control

**1. ¿Qué es una falla bizantina?**
Es una falla en la que un nodo sigue funcionando pero se comporta de forma
arbitraria o maliciosa: envía datos falsos o mensajes distintos a distintos nodos.
El nombre viene del problema de los generales bizantinos de Lamport, Shostak y Pease [1].

**2. ¿Por qué las fallas bizantinas son más complejas que las fallas por caída?**
Un nodo caído simplemente deja de responder y se detecta por timeout. Un nodo
bizantino sigue respondiendo y puede mentir de forma diferente a cada nodo. Por eso
no basta con detectarlo: hay que votar y comparar mensajes. Además, se necesitan
más réplicas (3f + 1 en lugar de 2f + 1).

**3. ¿Qué representa la expresión N ≥ 3f + 1?**
Es el número mínimo de nodos N necesario para llegar a un acuerdo correcto cuando
hasta f nodos son bizantinos [1], [2]. Garantiza que los honestos (N − f) formen un
quórum de 2f + 1 y sean mayoría frente a cualquier combinación de votos falsos.

**4. ¿Cuántos nodos bizantinos puede tolerar un sistema de 7 nodos?**
Puede tolerar f = ⌊(7 − 1) / 3⌋ = **2** nodos bizantinos, porque 7 ≥ 3·2 + 1.
En la práctica, N = 7 con f = 2 obtuvo 100 % de consenso.

**5. ¿Qué papel cumple el coordinador elegido mediante Bully?**
El algoritmo Bully [5] elige como coordinador al nodo activo de mayor
identificador. El coordinador inicia la votación, recopila los votos y anuncia la
decisión. En esta práctica el coordinador es **fijo (ms-ordenes)** y se asume
honesto; no se ejecutó Bully.

**6. ¿Cómo afectan los mensajes contradictorios al consenso?**
Hacen que cada nodo honesto vea un conteo distinto de votos. Por eso pueden tomar
decisiones diferentes o no alcanzar quórum. En la ronda 1 con f = 2, Órdenes vio
4/0 y aprobó, mientras que Catálogo vio 2/2 y quedó sin decisión.

**7. ¿Qué diferencias existen entre consenso tradicional y consenso BFT?**
El consenso tradicional (Paxos, Raft) supone que los nodos solo fallan por caída y
necesita 2f + 1 nodos. El consenso BFT (por ejemplo PBFT [2]) supone que los nodos
pueden mentir. Por eso necesita 3f + 1 nodos, más rondas de mensajes y,
normalmente, firmas o autenticación de mensajes.

**8. ¿Qué aplicaciones reales utilizan mecanismos de tolerancia a fallas bizantinas?**
Blockchains y libros contables distribuidos como Tendermint/CometBFT [6] y el
servicio de ordenamiento BFT de Hyperledger Fabric. También sistemas de control de
vuelo y aviónica con redundancia y votación, y sistemas críticos como los
financieros o de infraestructura.

**9. ¿Qué ocurre cuando el número de nodos bizantinos supera el límite permitido?**
El sistema ya no puede garantizar seguridad ni acuerdo: los honestos pueden decidir
distinto o quedarse sin decisión. En la práctica, N = 4 con f = 2 bajó al 55 % de
rondas con consenso.

**10. ¿Cuál es la relación entre disponibilidad, consistencia y tolerancia a fallas en sistemas distribuidos?**
Según el teorema CAP [7], [8], ante una partición de red no se puede tener a la vez
consistencia fuerte y disponibilidad total. Tolerar más fallas exige más réplicas y
quórums más grandes. Esto mejora la consistencia, pero el sistema puede dejar de
responder (perder disponibilidad) si no reúne el quórum.

## 6. Conclusiones

1. Se integró una simulación de consenso BFT en ms-ordenes sin tocar la lógica de
   compras, las bases de datos ni las colas de RabbitMQ. Se accede a ella desde el
   gateway en `/ordenes/bft/panel` y `/ordenes/bft/simular`.
2. Con N = 4 el sistema tolera un nodo bizantino (100 % de consenso), pero no dos
   (55 %). Esto confirma la condición N ≥ 3f + 1.
3. Al aumentar a N = 7 se vuelven a tolerar 2 bizantinos (100 %), porque los 5
   honestos alcanzan el quórum por sí solos.
4. Los mensajes contradictorios no siempre rompen el consenso, pero cuando f supera
   el límite basta una ronda desfavorable para que los nodos honestos no coincidan.
   El sistema debe estar dimensionado para el peor caso.
5. Limitaciones: los votos se simulan en un solo proceso (ms-ordenes), no hay
   comunicación real entre servicios ni firmas de mensajes, y el coordinador es
   fijo y se asume honesto.

## 7. Bibliografía

[1] L. Lamport, R. Shostak, and M. Pease, "The Byzantine generals problem," *ACM Trans. Program. Lang. Syst.*, vol. 4, no. 3, pp. 382–401, Jul. 1982.

[2] M. Castro and B. Liskov, "Practical Byzantine fault tolerance," in *Proc. 3rd USENIX Symp. Operating Systems Design and Implementation (OSDI)*, New Orleans, LA, USA, 1999, pp. 173–186.

[3] M. Pease, R. Shostak, and L. Lamport, "Reaching agreement in the presence of faults," *J. ACM*, vol. 27, no. 2, pp. 228–234, Apr. 1980.

[4] M. van Steen and A. S. Tanenbaum, *Distributed Systems*, 3rd ed. distributed-systems.net, 2017.

[5] H. Garcia-Molina, "Elections in a distributed computing system," *IEEE Trans. Comput.*, vol. C-31, no. 1, pp. 48–59, Jan. 1982.

[6] E. Buchman, J. Kwon, and Z. Milosevic, "The latest gossip on BFT consensus," arXiv:1807.04938, 2018.

[7] E. Brewer, "CAP twelve years later: How the 'rules' have changed," *Computer*, vol. 45, no. 2, pp. 23–29, Feb. 2012.

[8] S. Gilbert and N. Lynch, "Brewer's conjecture and the feasibility of consistent, available, partition-tolerant web services," *ACM SIGACT News*, vol. 33, no. 2, pp. 51–59, Jun. 2002.

## 8. Declaración de uso de IA

Se utilizó el asistente de IA Claude (Anthropic), mediante Claude Code, como apoyo
para revisar el repositorio, integrar el controlador `ConsensoBftController.java`
en ms-ordenes, configurar el contenedor de ejecución, ejecutar las pruebas a
través del gateway y redactar el borrador de este informe. La lógica del
controlador la proporcionó el estudiante y no fue modificada por la IA. Los
resultados reportados son los obtenidos realmente en la ejecución. El contenido fue
revisado por los integrantes, que asumen la responsabilidad del trabajo entregado.
