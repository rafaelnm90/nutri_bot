package org.json;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Imitação mínima do org.json só para compilar e testar as regras do app nesta
 * máquina (o Maven Central está bloqueado). Segue a semântica do org.json do
 * Android: nos métodos opt*, chave ausente devolve o padrão e texto numérico vale
 * como número; num null explícito, o optString devolve a palavra "null", e o put
 * de um valor nulo tira a chave.
 */
public class JSONObject {
    public static final Object NULL = new Object() {
        @Override public String toString() { return "null"; }
    };

    final Map<String, Object> mapa = new LinkedHashMap<>();

    public JSONObject() {}

    public JSONObject(String fonte) {
        Object v = new Leitor(fonte).valor();
        if (!(v instanceof JSONObject)) throw new JSONException("não é objeto");
        mapa.putAll(((JSONObject) v).mapa);
    }

    public JSONObject put(String k, Object v) { if (v == null) mapa.remove(k); else mapa.put(k, v); return this; }
    public JSONObject put(String k, double v) { mapa.put(k, v); return this; }
    public JSONObject put(String k, int v) { mapa.put(k, v); return this; }
    public JSONObject put(String k, long v) { mapa.put(k, v); return this; }
    public JSONObject put(String k, boolean v) { mapa.put(k, v); return this; }

    public Object opt(String k) { return mapa.get(k); }
    public java.util.Iterator<String> keys() { return mapa.keySet().iterator(); }
    public boolean has(String k) { return mapa.containsKey(k); }
    public boolean isNull(String k) { Object v = mapa.get(k); return v == null || v == NULL; }
    public int length() { return mapa.size(); }

    public String optString(String k) { return optString(k, ""); }
    public String optString(String k, String padrao) { return Leitor.comoTexto(opt(k), padrao); }
    public double optDouble(String k) { return optDouble(k, Double.NaN); }
    public double optDouble(String k, double padrao) { Number n = Leitor.comoNumero(opt(k)); return n == null ? padrao : n.doubleValue(); }
    public int optInt(String k) { return optInt(k, 0); }
    public int optInt(String k, int padrao) { Number n = Leitor.comoNumero(opt(k)); return n == null ? padrao : n.intValue(); }
    public boolean optBoolean(String k) { return optBoolean(k, false); }
    public boolean optBoolean(String k, boolean padrao) { return Leitor.comoBooleano(opt(k), padrao); }
    public JSONObject optJSONObject(String k) { Object v = opt(k); return v instanceof JSONObject ? (JSONObject) v : null; }
    public JSONArray optJSONArray(String k) { Object v = opt(k); return v instanceof JSONArray ? (JSONArray) v : null; }

    @Override public String toString() {
        StringBuilder sb = new StringBuilder("{");
        boolean primeiro = true;
        for (Map.Entry<String, Object> e : mapa.entrySet()) {
            if (!primeiro) sb.append(',');
            primeiro = false;
            sb.append(Leitor.aspas(e.getKey())).append(':').append(Leitor.escrever(e.getValue()));
        }
        return sb.append('}').toString();
    }
}
