package com.ecommerce.ordenes.controller;

import java.util.*;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * APE 11: simulacion de consenso con fallas bizantinas en el e-commerce.
 * Coordinador: ms-ordenes. Decision: aprobar la transaccion (orden de compra).
 * Los votos se simulan en memoria; no modifica ordenes, stock ni colas reales.
 */
@RestController
public class ConsensoBftController {

    private static final List<String> NODOS_4 =
            List.of("Catálogo", "Carrito", "Notificaciones", "Órdenes");
    private static final List<String> NODOS_7 =
            List.of("Catálogo", "Carrito", "Notificaciones", "Usuarios", "Gateway", "Catálogo-2", "Órdenes");
    private static final List<String> BIZANTINOS = List.of("Carrito", "Notificaciones");

    @GetMapping(value = "/ordenes/bft/simular", produces = "application/json")
    public Map<String, Object> simular(
            @RequestParam(name = "n", defaultValue = "4") int n,
            @RequestParam(name = "f", defaultValue = "0") int f,
            @RequestParam(name = "rondas", defaultValue = "5") int rondas) {
        List<String> nodos = n == 7 ? NODOS_7 : NODOS_4;
        n = nodos.size();
        f = Math.max(0, Math.min(f, 2));
        rondas = Math.max(1, Math.min(rondas, 100));
        List<String> bizantinos = BIZANTINOS.subList(0, f);
        int quorum = n - (n - 1) / 3;   // con N = 3f + 1 equivale a 2f + 1
        Random azar = new Random(11);   // semilla fija: resultados repetibles

        List<Object> detalle = new ArrayList<>();
        int conConsenso = 0;
        for (int i = 1; i <= rondas; i++) {
            Map<String, Object> r = ronda(i, nodos, bizantinos, quorum, azar);
            if ((Boolean) r.get("consenso")) conConsenso++;
            detalle.add(r);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("coordinador", "Órdenes");
        res.put("n", n);
        res.put("f", f);
        res.put("bizantinos", bizantinos);
        res.put("quorum", quorum);
        res.put("cumple", n >= 3 * f + 1);
        res.put("porcentaje", conConsenso * 100 / rondas);
        res.put("rondas", detalle);
        return res;
    }

    private Map<String, Object> ronda(int num, List<String> nodos, List<String> bizantinos,
                                      int quorum, Random azar) {
        List<String> honestos = new ArrayList<>(nodos);
        honestos.removeAll(bizantinos);

        // envios.get(emisor).get(receptor) = voto
        Map<String, Map<String, String>> envios = new LinkedHashMap<>();
        for (String emisor : nodos) {
            boolean bizantino = bizantinos.contains(emisor);
            Map<String, String> fila = new LinkedHashMap<>();
            for (String receptor : honestos)
                fila.put(receptor, bizantino && azar.nextBoolean() ? "NO" : "SI");
            if (bizantino) {            // SI a unos, NO a otros
                List<String> h = new ArrayList<>(honestos);
                Collections.shuffle(h, azar);
                fila.put(h.get(0), "SI");
                fila.put(h.get(1), "NO");
            }
            envios.put(emisor, fila);
        }

        Set<String> decisiones = new TreeSet<>();
        List<Object> recibidos = new ArrayList<>();
        for (String receptor : honestos) {  // cada nodo honesto cuenta sus votos
            Map<String, String> votos = new LinkedHashMap<>();
            int si = 0;
            for (String emisor : nodos) {
                String v = envios.get(emisor).get(receptor);
                votos.put(emisor, v);
                if (v.equals("SI")) si++;
            }
            int no = nodos.size() - si;
            String d = si >= quorum ? "APROBADA" : no >= quorum ? "RECHAZADA" : "SIN DECISIÓN";
            decisiones.add(d);
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("nodo", receptor);
            x.put("votos", votos);
            x.put("si", si);
            x.put("no", no);
            x.put("decision", d);
            recibidos.add(x);
        }
        boolean consenso = decisiones.size() == 1 && !decisiones.contains("SIN DECISIÓN");

        List<String> inconsistencias = new ArrayList<>();
        for (String b : bizantinos) inconsistencias.add(b + " envió " + envios.get(b));

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("ronda", num);
        r.put("recibidos", recibidos);
        r.put("inconsistencias", inconsistencias);
        r.put("consenso", consenso);
        r.put("decisionFinal", consenso ? decisiones.iterator().next() : "SIN CONSENSO");
        return r;
    }

    @GetMapping(value = "/ordenes/bft/panel", produces = "text/html;charset=UTF-8")
    public String panel() {
        return """
<!DOCTYPE html><html lang="es"><head><meta charset="UTF-8"><title>APE 11 - Consenso BFT</title>
<style>
body{font-family:system-ui,sans-serif;max-width:980px;margin:24px auto;padding:0 16px;color:#222;background:#fafafa}
h1{font-size:24px;margin:0 0 4px}h1 b{color:#e8700a}
button{background:#e8700a;color:#fff;border:0;border-radius:18px;padding:9px 16px;margin:12px 6px 12px 0;cursor:pointer;font-size:14px}
table{border-collapse:collapse;width:100%;background:#fff;margin:6px 0}td,th{border:1px solid #ddd;padding:6px 9px;text-align:left;font-size:14px}
th{background:#f3f3f3}.SI{color:#17803d;font-weight:600}.NO{color:#c01f1f;font-weight:600}
.box{background:#fff;border:1px solid #ddd;border-radius:8px;padding:12px;margin:12px 0}
.bar{background:#e8700a;height:20px;border-radius:3px}h3{margin:0 0 6px}p{margin:6px 0}
</style></head><body>
<h1><b>E-commerce</b> · Consenso BFT</h1>
<p>Decisión: <b>Aprobar Transacción</b> · Coordinador: <b>ms-ordenes</b></p>
<button onclick="ver(0)">0 bizantinos</button><button onclick="ver(1)">1 bizantino</button>
<button onclick="ver(2)">2 bizantinos</button><button onclick="comparar()">Comparar</button>
<div id="o"></div>
<script>
const o=document.getElementById('o');
const pedir=(n,f,r)=>fetch('simular?n='+n+'&f='+f+'&rondas='+r).then(x=>x.json());
async function ver(f){
 const d=await pedir(4,f,5);
 let h='<p><b>N=4, f='+f+'</b> · Bizantinos: '+(d.bizantinos.join(', ')||'ninguno')+' · Quórum: '+d.quorum+' · Rondas con consenso: '+d.porcentaje+'%</p>';
 for(const r of d.rondas){
  h+='<div class="box"><h3>Ronda '+r.ronda+': <span class="'+(r.consenso?'SI':'NO')+'">'+r.decisionFinal+'</span></h3><table><tr><th>Nodo honesto</th>';
  for(const e of Object.keys(r.recibidos[0].votos))h+='<th>Voto de '+e+'</th>';
  h+='<th>SI / NO</th><th>Decide</th></tr>';
  for(const x of r.recibidos){
   h+='<tr><td>'+x.nodo+(x.nodo===d.coordinador?' (coord.)':'')+'</td>';
   for(const v of Object.values(x.votos))h+='<td class="'+v+'">'+v+'</td>';
   h+='<td>'+x.si+' / '+x.no+'</td><td>'+x.decision+'</td></tr>';}
  h+='</table>';
  for(const i of r.inconsistencias)h+='<p class="NO">Inconsistencia: '+i+'</p>';
  h+='</div>';}
 o.innerHTML=h;}
async function comparar(){
 let h='<div class="box"><h3>Comparación (100 rondas por caso)</h3><table><tr><th>N</th><th>f</th><th>3f+1</th><th>N ≥ 3f+1</th><th>Quórum</th><th>Rondas con consenso</th><th style="width:40%"></th></tr>';
 for(const [n,f] of [[4,0],[4,1],[4,2],[7,2]]){
  const d=await pedir(n,f,100);
  h+='<tr><td>'+n+'</td><td>'+f+'</td><td>'+(3*f+1)+'</td><td class="'+(d.cumple?'SI':'NO')+'">'+(d.cumple?'Cumple':'No cumple')+'</td><td>'+d.quorum+'</td><td>'+d.porcentaje+'%</td><td><div class="bar" style="width:'+d.porcentaje+'%"></div></td></tr>';}
 o.innerHTML=h+'</table></div>';}
</script></body></html>
""";
    }
}
