"""
Gera o app/src/main/assets/taco.json a partir da planilha oficial da TACO
(Tabela Brasileira de Composição de Alimentos, 4ª edição, NEPA/UNICAMP), completada
com a tabela de composição do IBGE (POF 2008-2009).

Roda no GitHub Actions (workflow App Calorias: TACO, .github/workflows/app_calorias_taco.yml
na raiz do repositório), que tem acesso ao site da UNICAMP:
procura a planilha nos endereços conhecidos e nas páginas do NEPA, junta as abas
pelo número do alimento e grava, por alimento, nome, categoria, kcal, proteína,
carboidrato, gordura, fibra, sódio, cálcio, ferro, zinco, potássio e vitaminas A
e C de 100 g (minerais e vitamina C em mg, vitamina A em mcg). O alimento sem a
energia na tabela ("*", em reavaliação) fica de fora.

Os outros minerais e vitaminas (NUTRIENTES) só entram quando há o dado: a chave que
falta quer dizer "não se sabe", e o 0 é zero mesmo. O que a TACO não analisou
(selênio, folato, vitaminas B12, D e E, e as células vazias) vem da tabela do IBGE,
pelo par de ferramentas/nutrientes_mapa.tsv (nome na TACO, código e preparo no IBGE).
Do que ela mediu só em parte (SO_PARTE_NA_TACO), vale o total do IBGE.
No IBGE, o "-" das linhas cuja referência é o NDSR (código 1) é o zero exato da
publicação; nas outras referências, é dado que falta. Um dado do IBGE claramente errado
num alimento pode ser deixado de fora no mapa; um da TACO, em SEM_NA_TACO.
Alimento só vegetal não tem vitamina B12: os de ferramentas/vegetais.txt ficam com 0
quando nenhuma tabela a mediu.

    pip install pandas xlrd openpyxl requests
    python ferramentas/gerar_taco.py SAIDA.json              # baixa as planilhas
    python ferramentas/gerar_taco.py SAIDA.json IBGE.xls     # a do IBGE já baixada
"""
import io
import json
import os
import re
import sys
import unicodedata
import zipfile
from pathlib import Path
from urllib.parse import urljoin, urlparse

import pandas as pd
import requests

AGENTE = {"User-Agent": "Mozilla/5.0 (app Calorias; gerar tabela TACO)"}

# Endereços em que a planilha já esteve publicada. O site muda de tempos em
# tempos; se nenhum responder, as páginas abaixo são lidas atrás do link novo.
PLANILHAS_CONHECIDAS = [
    "https://www.nepa.unicamp.br/wp-content/uploads/sites/27/2023/10/Taco-4a-Edicao.xlsx",
    "https://www.nepa.unicamp.br/wp-content/uploads/sites/27/2023/10/Taco_4a_edicao_2011_TACO.xls",
    "http://www.nepa.unicamp.br/taco/contar/Taco_4a_edicao_2011_TACO.xls?arquivo=Taco_4a_edicao_2011_TACO.xls",
    "https://www.nepa.unicamp.br/taco/contar/Taco_4a_edicao_2011_TACO.xls?arquivo=Taco_4a_edicao_2011_TACO.xls",
]
PAGINAS = [
    "https://www.nepa.unicamp.br/",
    "https://www.nepa.unicamp.br/publicacoes/tabela-taco-excel/",
    "https://www.nepa.unicamp.br/publicacoes/",
    "https://www.nepa.unicamp.br/taco/",
    "https://www.nepa.unicamp.br/taco/tabela.php?ativo=tabela",
]
MAX_PAGINAS = 40

ZIP_DO_IBGE = (
    "https://ftp.ibge.gov.br/Orcamentos_Familiares/Pesquisa_de_Orcamentos_Familiares_2008_2009/"
    "Tabelas_de_Composicao_Nutricional_dos_Alimentos_Consumidos_no_Brasil/tabelacompleta.zip"
)
MAPA_NUTRIENTES = Path(__file__).resolve().parent / "nutrientes_mapa.tsv"
VEGETAIS = Path(__file__).resolve().parent / "vegetais.txt"

# Campo do taco.json -> (padrão no título da TACO, padrão no título do IBGE, casas decimais).
# Sem o padrão da TACO, a TACO não analisa o nutriente.
NUTRIENTES = {
    "magnesio": (r"\bmagnesio\b", r"\bmagnesio\b", 1),
    "fosforo": (r"\bfosforo\b", r"\bfosforo\b", 1),
    "manganes": (r"\bmanganes\b", r"\bmanganes\b", 2),
    "cobre": (r"\bcobre\b", r"\bcobre\b", 2),
    "selenio": (None, r"\bselenio\b", 1),
    "vitamina_b1": (r"\btiamina\b", r"\btiamina\b", 2),
    "vitamina_b2": (r"\briboflavina\b", r"\briboflavina\b", 2),
    "vitamina_b3": (r"\bniacina\b", r"^niacina\b", 2),
    "vitamina_b6": (r"\bpiridoxina\b", r"\bpiridoxina\b", 2),
    "folato": (None, r"\bfolato\b", 1),
    "vitamina_b12": (None, r"\bcobalamina\b", 2),
    "vitamina_d": (None, r"\bvitamina d\b", 2),
    "vitamina_e": (None, r"\bvitamina e\b", 2),
}

# O que a TACO mediu só em parte: na B6, só a piridoxina, uma das três formas. Carne, ovo e
# feijão saem como traço, quando o total é alto. Onde há o par no IBGE, que traz o total, vale o
# dele; sem o par, o traço não é zero, e fica sem o dado.
SO_PARTE_NA_TACO = {"vitamina_b6"}

# Valores da TACO visivelmente errados: muitas vezes acima do IBGE e dos alimentos parecidos da
# própria TACO (o mamão papaia tem 0,02 mg de cobre e o formosa, 1,36), a ponto de marcar a meta
# do dia como alcançada (um copo de mate na B1, uma garrafa de cerveja na niacina). Sem eles, vale
# o do IBGE, ou o alimento fica sem o dado.
SEM_NA_TACO = {
    "Chá, erva-doce, infusão 5%": {"vitamina_b1", "vitamina_b2"},
    "Chá, mate, infusão 5%": {"vitamina_b1"},
    "Chá, preto, infusão 5%": {"vitamina_b1", "vitamina_b2"},
    "Biscoito, doce, wafer, recheado de morango": {"vitamina_b6"},
    "Cerveja, pilsen 2": {"vitamina_b3"},
    "Charuto, de repolho": {"cobre"},
    "Chocolate, ao leite": {"vitamina_b6"},
    "Cocada branca": {"fosforo"},
    "Farinha, de mandioca, torrada": {"vitamina_b6"},
    "Leite, condensado": {"vitamina_b6"},
    "Mamão, Formosa, cru": {"cobre"},
    "Manga, Palmer, crua": {"vitamina_a"},
    "Nabo, cru": {"manganes"},
    "Paçoca, amendoim": {"vitamina_b6"},
    "Quibe, assado": {"cobre"},
    "Quibebe": {"cobre"},
    "Repolho, roxo, cru": {"cobre"},
    "Shoyu": {"vitamina_b1"},
}


def sem_acento(texto):
    return unicodedata.normalize("NFD", str(texto)).encode("ascii", "ignore").decode().lower()


def baixar(url):
    try:
        r = requests.get(url, headers=AGENTE, timeout=60)
    except requests.RequestException as e:
        print(f"  {url} -> falhou ({type(e).__name__})")
        return None
    print(f"  {url} -> {r.status_code}, {len(r.content)} bytes, {r.headers.get('content-type', '?')}")
    return r if r.status_code == 200 else None


def parece_planilha(conteudo):
    # .xls começa com o cabeçalho OLE; .xlsx é um zip.
    return conteudo[:8] == b"\xd0\xcf\x11\xe0\xa1\xb1\x1a\xe1" or conteudo[:2] == b"PK"


def achar_planilhas():
    """Devolve o conteúdo de cada planilha encontrada, na ordem em que apareceu."""
    print("Endereços conhecidos:")
    for url in PLANILHAS_CONHECIDAS:
        r = baixar(url)
        if r is not None and parece_planilha(r.content):
            yield url, r.content

    print("Procurando o link nas páginas do NEPA:")
    vistas, fila = set(), list(PAGINAS)
    while fila and len(vistas) < MAX_PAGINAS:
        pagina = fila.pop(0)
        if pagina in vistas:
            continue
        vistas.add(pagina)
        r = baixar(pagina)
        if r is None or "html" not in r.headers.get("content-type", ""):
            continue
        for href in re.findall(r'href=["\']([^"\']+)["\']', r.text, re.IGNORECASE):
            link = urljoin(pagina, href)
            if "nepa.unicamp.br" not in urlparse(link).netloc:
                continue
            nome = sem_acento(link)
            if re.search(r"\.xlsx?($|\?)", nome) and "taco" in nome:
                print(f"  link de planilha: {link}")
                p = baixar(link)
                if p is not None and parece_planilha(p.content):
                    yield link, p.content
            elif "taco" in nome and link not in vistas:
                fila.append(link)


def dado(valor):
    """
    Número de uma célula dos NUTRIENTES, ou None sem o dado. Na TACO, vazio e "*" são sem
    dado, e "Tr" (traço) e "NA" (não se aplica) são zero. O "-" do IBGE depende da
    referência da linha: ver ler_ibge.
    """
    if isinstance(valor, (int, float)) and not pd.isna(valor):
        return float(valor)
    texto = str(valor).strip().lower().replace(",", ".")
    if texto in ("tr", "na"):
        return 0.0
    try:
        return float(texto)
    except ValueError:
        return None


def numero(valor):
    """Número da célula; "Tr" (traço), "NA" (não se aplica), "*" e vazio viram 0."""
    if isinstance(valor, (int, float)) and not pd.isna(valor):
        return float(valor)
    texto = str(valor).strip().replace(",", ".")
    try:
        return float(texto)
    except ValueError:
        return 0.0


# Coluna da planilha -> campo do taco.json. Cada padrão é procurado no título da
# coluna sem acento; a vitamina A usa, alimento por alimento, o RAE e, quando ele vem
# vazio, o RE ou o retinol (muitos de origem animal só trazem o retinol).
COLUNAS = {
    "kcal": [r"energia.*kcal"],
    "proteina": [r"\bprote"],
    "gordura": [r"\blipid"],
    "carboidrato": [r"\bcarboid"],
    "fibra": [r"\bfibra"],
    "sodio": [r"\bsodio\b"],
    "calcio": [r"\bcalcio\b"],
    "ferro": [r"\bferro\b"],
    "zinco": [r"\bzinco\b"],
    "potassio": [r"\bpotassio\b"],
    "vitamina_c": [r"vitamina c\b"],
    "vitamina_a": [r"\brae\b", r"\bre\b", r"\bretinol\b"],
}
CASAS = {"kcal": 1, "sodio": 1, "calcio": 1, "potassio": 1, "vitamina_a": 1}
# Célula sem a análise: passa para a próxima coluna do mesmo campo.
SEM_ANALISE = {"", "na", "*"}


def titulo(celulas):
    """Junta as células empilhadas de uma coluna; "Carbo-" continua na de baixo."""
    texto = ""
    for parte in (sem_acento(c).strip() for c in celulas):
        if not parte:
            continue
        texto = texto[:-1] + parte if texto.endswith("-") else f"{texto} {parte}".strip()
    return texto


def ler_aba(tabela):
    """
    Alimentos de uma aba, por número do alimento: {numero: {"nome", "categoria",
    e os campos de COLUNAS que a aba tiver}}. Vazio se a aba não tem a coluna de
    descrição dos alimentos.
    """
    linhas = tabela.fillna("").astype(object).values.tolist()
    for i, linha in enumerate(linhas[:30]):
        if not any("descri" in sem_acento(c) for c in linha):
            continue
        # O cabeçalho ocupa até 3 linhas e termina na da descrição: os nomes ficam
        # acima das unidades (ex.: "Energia" em cima e "(kcal)" na linha de baixo).
        cabecalho = linhas[max(0, i - 2):i + 1]
        largura = max(len(l) for l in cabecalho)
        titulos = [titulo(l[c] for l in cabecalho if c < len(l)) for c in range(largura)]
        print(f"    cabeçalho na linha {i}: {titulos}")

        def colunas(padroes):
            """Uma coluna por padrão, na ordem de preferência."""
            achadas = []
            for padrao in padroes:
                for c, t in enumerate(titulos):
                    if re.search(padrao, t):
                        achadas.append(c)
                        break
            return achadas

        def coluna(padroes):
            return next(iter(colunas(padroes)), None)

        col_numero = coluna([r"\bnumero\b"])
        col_nome = coluna([r"descri"])
        if col_nome is None:
            return {}
        if col_numero is None:
            col_numero = 0
        campos = {campo: colunas(padroes) for campo, padroes in COLUNAS.items()}
        campos = {k: v for k, v in campos.items() if v}
        extras = {campo: coluna([taco]) for campo, (taco, _, _) in NUTRIENTES.items() if taco}
        extras = {k: v for k, v in extras.items() if v is not None}
        print(f"    colunas: numero={col_numero}, nome={col_nome}, {campos}, {extras}")

        alimentos, categoria = {}, None
        for l in linhas[i + 1:]:
            if len(l) <= max([col_numero, col_nome] + [c for v in campos.values() for c in v] + list(extras.values())):
                continue
            ident = numero(l[col_numero])
            if ident <= 0:
                # Linha com um texto só: o título da categoria dos alimentos que vêm a seguir.
                textos = [str(c).strip() for c in l if str(c).strip()]
                if len(textos) == 1 and numero(textos[0]) == 0 and not any(
                    p in sem_acento(textos[0]) for p in ("descri", "energia", "tabela", "numero")
                ):
                    categoria = re.sub(r"\s+", " ", textos[0])
                continue
            nome = re.sub(r"\s+", " ", str(l[col_nome])).strip()
            if not nome:
                continue
            item = {"nome": nome, "categoria": categoria}
            for campo, candidatas in campos.items():
                c = next((c for c in candidatas if str(l[c]).strip().lower() not in SEM_ANALISE), candidatas[0])
                # "*" é valor em reavaliação na TACO. Sem a energia, o alimento fica
                # de fora: com 0 kcal, o app contaria errado.
                if campo == "kcal" and str(l[c]).strip() == "*":
                    continue
                item[campo] = round(numero(l[c]), CASAS.get(campo, 2))
            for campo, c in extras.items():
                v = dado(l[c])
                traco_de_uma_parte = campo in SO_PARTE_NA_TACO and str(l[c]).strip().lower() == "tr"
                if v is not None and not traco_de_uma_parte:
                    item[campo] = round(v, NUTRIENTES[campo][2])
            alimentos.setdefault(int(ident), item)
        return alimentos
    return {}


def ler_ibge(conteudo):
    """
    A tabela do IBGE: {(codigo, preparo): (nome, {campo de NUTRIENTES: valor})}, só com os
    campos que têm o dado. Na linha do NDSR (referência 1), o "-" é zero. Falha se o
    cabeçalho não tiver todas as colunas.
    """
    linhas = pd.read_excel(io.BytesIO(conteudo), header=None).fillna("").astype(object).values.tolist()
    inicio = next(i for i, l in enumerate(linhas[:10]) if any("magnesio" in sem_acento(c) for c in l))
    titulos = [re.sub(r"\s+", " ", sem_acento(c)).strip() for c in linhas[inicio]]

    def coluna(padrao):
        return next(c for c, t in enumerate(titulos) if re.search(padrao, t))

    codigo, preparo = coluna(r"codigo do alimento"), coluna(r"codigo da preparacao")
    nome = coluna(r"descricao do alimento")
    # "REFERÊNCIA" vem partida em duas linhas na célula.
    referencia = coluna(r"^refe ?rencia$")
    colunas = {campo: coluna(ibge) for campo, (_, ibge, _) in NUTRIENTES.items()}
    tabela = {}
    for l in linhas[inicio + 1:]:
        if dado(l[codigo]) is None:
            continue
        ndsr = dado(l[referencia]) == 1
        valores = {campo: 0.0 if ndsr and str(l[c]).strip() == "-" else dado(l[c])
                   for campo, c in colunas.items()}
        tabela[(int(dado(l[codigo])), int(dado(l[preparo])))] = (
            str(l[nome]).strip(),
            {campo: round(v, NUTRIENTES[campo][2]) for campo, v in valores.items() if v is not None},
        )
    return tabela


def ler_mapa(texto):
    """
    nutrientes_mapa.tsv: nome na TACO, código, preparo, nome e preparo no IBGE e, se houver,
    os campos de NUTRIENTES que não valem para o alimento (separados por vírgula).
    """
    mapa = {}
    for linha in texto.splitlines():
        if not linha.strip() or linha.startswith("#"):
            continue
        colunas = linha.split("\t")
        nome, codigo, preparo, nome_ibge = colunas[:4]
        if nome in mapa:
            raise SystemExit(f"nutrientes_mapa.tsv: {nome} repetido")
        sem = {c.strip() for c in colunas[5].split(",") if c.strip()} if len(colunas) > 5 else set()
        if sem - set(NUTRIENTES):
            raise SystemExit(f"nutrientes_mapa.tsv: {nome} com campo desconhecido: {sorted(sem - set(NUTRIENTES))}")
        mapa[nome] = (int(codigo), int(preparo), nome_ibge, sem)
    return mapa


def tirar_erros_da_taco(alimentos):
    """Tira os valores de SEM_NA_TACO. Falha se o nome não estiver mais na TACO."""
    sobrando = sorted(set(SEM_NA_TACO) - {a["nome"] for a in alimentos})
    if sobrando:
        raise SystemExit(f"SEM_NA_TACO: não existe na TACO: {sobrando}")
    for a in alimentos:
        for campo in SEM_NA_TACO.get(a["nome"], ()):
            a.pop(campo, None)


def ler_vegetais(texto):
    """vegetais.txt: um nome da TACO por linha; vazias e comentários (#) não contam."""
    return {l.strip() for l in texto.splitlines() if l.strip() and not l.startswith("#")}


def zerar_b12_dos_vegetais(alimentos, vegetais):
    """
    Põe B12 0 nos alimentos de vegetais.txt sem o dado. Falha com nome que não é da TACO
    ou que tem B12 na tabela (então não é só vegetal).
    """
    sobrando = sorted(vegetais - {a["nome"] for a in alimentos})
    if sobrando:
        raise SystemExit(f"vegetais.txt: não existe na TACO: {sobrando[:10]}")
    for a in alimentos:
        if a["nome"] not in vegetais:
            continue
        if a.get("vitamina_b12", 0) > 0:
            raise SystemExit(f"vegetais.txt: {a['nome']} tem B12 na tabela")
        a["vitamina_b12"] = 0.0


def completar(alimentos, ibge, mapa):
    """
    Põe nos alimentos o dado do IBGE que falta na TACO, pelo mapa; nos de SO_PARTE_NA_TACO, o do
    IBGE vale mesmo com o número da TACO. Falha com par errado.
    """
    nomes = {a["nome"] for a in alimentos}
    sobrando = sorted(set(mapa) - nomes)
    if sobrando:
        raise SystemExit(f"nutrientes_mapa.tsv: não existe na TACO: {sobrando[:10]}")
    for a in alimentos:
        if a["nome"] not in mapa:
            continue
        codigo, preparo, nome_ibge, sem = mapa[a["nome"]]
        achado = ibge.get((codigo, preparo))
        if achado is None or sem_acento(achado[0]) != sem_acento(nome_ibge):
            raise SystemExit(f"nutrientes_mapa.tsv: {a['nome']} -> {codigo}/{preparo} não é {nome_ibge}")
        for campo, valor in achado[1].items():
            if campo in sem:
                continue
            if campo in SO_PARTE_NA_TACO:
                a[campo] = valor
            else:
                a.setdefault(campo, valor)


def planilha_do_ibge(caminho):
    if caminho:
        return Path(caminho).read_bytes()
    r = baixar(ZIP_DO_IBGE)
    if r is None:
        raise SystemExit("Não deu para baixar a tabela do IBGE.")
    with zipfile.ZipFile(io.BytesIO(r.content)) as z:
        return z.read(next(n for n in z.namelist() if n.lower().endswith((".xls", ".xlsx"))))


def ler_planilha(conteudo):
    """Junta as abas pelo número do alimento: a primeira que traz um campo é a que vale."""
    # Sem os padrões do pandas, o "NA" ("não se aplica", zero) não vira célula vazia (sem dado).
    abas = pd.read_excel(io.BytesIO(conteudo), sheet_name=None, header=None, keep_default_na=False)
    juntos = {}
    for nome, tabela in abas.items():
        print(f"  aba '{nome}': {tabela.shape[0]} linhas x {tabela.shape[1]} colunas")
        da_aba = ler_aba(tabela)
        print(f"    {len(da_aba)} alimentos")
        for ident, item in da_aba.items():
            atual = juntos.setdefault(ident, {})
            for campo, valor in item.items():
                # Na aba da composição, o alimento 540 (feijoada) vem com o nome "L":
                # vale o nome de verdade, de outra aba.
                nome_quebrado = campo == "nome" and len(atual.get(campo, "")) <= 2 < len(valor)
                if campo not in atual or (campo == "categoria" and not atual[campo]) or nome_quebrado:
                    atual[campo] = valor
    alimentos = [juntos[i] for i in sorted(juntos) if "kcal" in juntos[i]]
    if len(alimentos) < 300:
        return []
    # Coluna não reconhecida: melhor falhar que gravar a tabela sem ela.
    faltando = [campo for campo in COLUNAS if sum(campo in a for a in alimentos) < 300]
    if faltando:
        print(f"  colunas não encontradas: {faltando}")
        return []
    sem_energia = [juntos[i]["nome"] for i in sorted(juntos) if "kcal" not in juntos[i]]
    if sem_energia:
        print(f"  sem a energia na tabela, fora: {sem_energia}")
    return alimentos


def main():
    saida = sys.argv[1]
    for url, conteudo in achar_planilhas():
        print(f"Lendo {url}")
        alimentos = ler_planilha(conteudo)
        if alimentos:
            # Nome repetido (cabeçalho de página, aba duplicada): fica o primeiro.
            vistos, unicos = set(), []
            for a in alimentos:
                if a["nome"] not in vistos:
                    vistos.add(a["nome"])
                    unicos.append(a)
            # Antes de completar: o que sai pode vir do IBGE.
            tirar_erros_da_taco(unicos)
            completar(
                unicos,
                ler_ibge(planilha_do_ibge(sys.argv[2] if len(sys.argv) > 2 else None)),
                ler_mapa(MAPA_NUTRIENTES.read_text(encoding="utf-8")),
            )
            zerar_b12_dos_vegetais(unicos, ler_vegetais(VEGETAIS.read_text(encoding="utf-8")))
            # A pasta assets não existe no checkout enquanto não há arquivo nela.
            os.makedirs(os.path.dirname(saida) or ".", exist_ok=True)
            with open(saida, "w", encoding="utf-8") as f:
                json.dump(unicos, f, ensure_ascii=False, indent=0)
            categorias = sorted({a["categoria"] or "-" for a in unicos})
            print(f"OK: {len(unicos)} alimentos, {len(categorias)} categorias -> {saida}")
            for campo in COLUNAS:
                print(f"  {campo}: {sum(1 for a in unicos if a.get(campo))} alimentos com valor")
            for campo in NUTRIENTES:
                print(f"  {campo}: {sum(1 for a in unicos if campo in a)} alimentos com o dado")
            print("Categorias:", categorias)
            for a in unicos[:5] + unicos[-3:]:
                print("  exemplo:", a)
            return 0
    print("Nenhuma planilha da TACO encontrada ou lida.")
    return 1


if __name__ == "__main__":
    sys.exit(main())
