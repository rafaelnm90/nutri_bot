"""
Gera o app/src/main/assets/medidas.json: as medidas caseiras (colher, concha, unidade) dos
alimentos da TACO, com os gramas da Tabela de Medidas Referidas para os Alimentos Consumidos no
Brasil, do IBGE (Pesquisa de Orçamentos Familiares 2008-2009).

O casamento dos nomes está em ferramentas/medidas_mapa.tsv: nome na TACO, alimento e preparo na
tabela do IBGE e as medidas, na ordem em que a tela mostra ("*" na frente da medida com que a
quantidade abre). Os gramas vêm sempre da planilha do IBGE, nunca escritos à mão.

    pip install xlrd
    python ferramentas/gerar_medidas.py                  # baixa a planilha do FTP do IBGE
    python ferramentas/gerar_medidas.py PLANILHA.xls     # planilha já baixada
"""
import hashlib
import io
import json
import re
import sys
import urllib.request
import zipfile
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
MAPA = RAIZ / "ferramentas" / "medidas_mapa.tsv"
TACO = RAIZ / "app" / "src" / "main" / "assets" / "taco.json"
SAIDA = RAIZ / "app" / "src" / "main" / "assets" / "medidas.json"

FONTE = (
    "IBGE, Pesquisa de Orçamentos Familiares 2008-2009, "
    "Tabela de Medidas Referidas para os Alimentos Consumidos no Brasil"
)
ZIP_DO_IBGE = (
    "https://ftp.ibge.gov.br/Orcamentos_Familiares/Pesquisa_de_Orcamentos_Familiares_2008_2009/"
    "Tabela_de_Medidas_Referidas_para_os_Alimentos_Consumidos_no_Brasil/tabelamedidas_bd.zip"
)

# Quantas medidas a tela mostra de um alimento, no máximo.
MAXIMO_POR_ALIMENTO = 4

# Nome da medida no IBGE -> (uma, várias) no app. Ficam de fora o grama, o quilo e o litro (são o
# próprio número), a porção do Guia Alimentar (não se vê no prato) e os pratos (variam demais).
MEDIDAS = {
    "UNIDADE": ("unidade", "unidades"),
    "UNIDADE PEQUENA": ("unidade pequena", "unidades pequenas"),
    "FATIA": ("fatia", "fatias"),
    "PEDACO": ("pedaço", "pedaços"),
    "RODELA": ("rodela", "rodelas"),
    "METADE": ("metade", "metades"),
    "GOMO": ("gomo", "gomos"),
    "BAGO": ("bago", "bagos"),
    "CACHO": ("cacho", "cachos"),
    "ESPIGA": ("espiga", "espigas"),
    "FOLHA": ("folha", "folhas"),
    "RAMO": ("ramo", "ramos"),
    "MACO": ("maço", "maços"),
    "PUNHADO": ("punhado", "punhados"),
    "BOLA": ("bola", "bolas"),
    "BARRA": ("barra", "barras"),
    "TABLETE": ("tablete", "tabletes"),
    "BIFE": ("bife", "bifes"),
    "FILE": ("filé", "filés"),
    "POSTA": ("posta", "postas"),
    "COXA": ("coxa", "coxas"),
    "SOBRECOXA": ("sobrecoxa", "sobrecoxas"),
    "ASA": ("asa", "asas"),
    "PEITO": ("peito", "peitos"),
    "COSTELA": ("costela", "costelas"),
    "ESPETO": ("espeto", "espetos"),
    "ESPETINHO": ("espetinho", "espetinhos"),
    "COLHER DE SOPA": ("colher de sopa", "colheres de sopa"),
    "COLHER DE ARROZ/SERVIR": ("colher de servir", "colheres de servir"),
    "COLHER DE SOBREMESA": ("colher de sobremesa", "colheres de sobremesa"),
    "COLHER DE CHA": ("colher de chá", "colheres de chá"),
    "COLHER DE CAFE": ("colher de café", "colheres de café"),
    "PONTA DE FACA": ("ponta de faca", "pontas de faca"),
    "GARFADA": ("garfada", "garfadas"),
    "CONCHA": ("concha", "conchas"),
    "ESCUMADEIRA": ("escumadeira", "escumadeiras"),
    "PEGADOR": ("pegador", "pegadores"),
    "TIGELA": ("tigela", "tigelas"),
    "CUMBUCA": ("cumbuca", "cumbucas"),
    "COPO AMERICANO": ("copo americano", "copos americanos"),
    "COPO DE CAFEZINHO": ("copo de cafezinho", "copos de cafezinho"),
    "COPO DE REQUEIJAO": ("copo de requeijão", "copos de requeijão"),
    "COPO MEDIO": ("copo médio", "copos médios"),
    "COPO GRANDE": ("copo grande", "copos grandes"),
    "XICARA DE CAFE": ("xícara de café", "xícaras de café"),
    "XICARA DE CHA": ("xícara de chá", "xícaras de chá"),
    "CANECA": ("caneca", "canecas"),
    "TACA": ("taça", "taças"),
    "DOSE": ("dose", "doses"),
    "POTE": ("pote", "potes"),
    "PACOTE": ("pacote", "pacotes"),
    "SACHE": ("sachê", "sachês"),
    "SACO": ("saco", "sacos"),
    "CASQUINHA": ("casquinha", "casquinhas"),
    "BISNAGA": ("bisnaga", "bisnagas"),
    # Lata sem o tamanho na tabela: a de atum (135 g) e a de sardinha (125 g).
    "LATA (N. E.)": ("lata", "latas"),
}
# "LATA (350 ML)", "GARRAFA (1,5 L)": a medida já diz o tamanho.
RECIPIENTE = re.compile(r"^(LATA|GARRAFA) \((\d+(?:,\d+)?) (ML|L)\)$")


def nomes_no_app(medida):
    """("copo americano", "copos americanos"), ou None se a medida não vai para a tela."""
    if medida in MEDIDAS:
        return MEDIDAS[medida]
    m = RECIPIENTE.match(medida)
    if m:
        tipo, tamanho, unidade = m.group(1).lower(), m.group(2), m.group(3).replace("ML", "ml")
        return f"{tipo} ({tamanho} {unidade})", f"{tipo}s ({tamanho} {unidade})"
    return None


def limpo(texto):
    return re.sub(r"\s+", " ", str(texto)).strip()


def ler_tabela(linhas):
    """{(alimento, preparo, medida): gramas} das linhas da planilha de banco de dados do IBGE."""
    tabela = {}
    for linha in linhas:
        if len(linha) < 9:
            continue
        try:
            float(linha[0])  # as linhas de título e de rodapé não têm o código do alimento
            gramas = float(linha[8])
        except (TypeError, ValueError):
            continue
        chave = (limpo(linha[1]), limpo(linha[3]), limpo(linha[5]))
        if gramas > 0:
            tabela[chave] = gramas
    return tabela


def ler_mapa(texto):
    """[(linha, nome na TACO, alimento, preparo, [medidas], padrão)] do medidas_mapa.tsv."""
    casos = []
    for n, linha in enumerate(texto.splitlines(), 1):
        if not linha.strip() or linha.startswith("#"):
            continue
        partes = [p.strip() for p in linha.split("\t")]
        if len(partes) != 4:
            raise SystemExit(f"mapa, linha {n}: esperava 4 colunas separadas por TAB, vieram {len(partes)}")
        nome, alimento, preparo, lista = partes
        medidas, padrao = [], None
        # "GARRAFA (1,5 L)" tem vírgula no nome: só separa nas de fora dos parênteses.
        for medida in (m.strip() for m in re.split(r",(?![^()]*\))", lista)):
            if medida.startswith("*"):
                medida = medida[1:].strip()
                if padrao is not None:
                    raise SystemExit(f"mapa, linha {n}: duas medidas com *")
                padrao = medida
            medidas.append(medida)
        casos.append((n, nome, alimento, preparo, medidas, padrao))
    return casos


def marca_do_mapa(mapa):
    """Muda quando muda alguma linha do mapa (comentário não conta): o teste acusa o json velho."""
    linhas = [caso[1:] for caso in mapa]
    return hashlib.sha256(json.dumps(linhas, ensure_ascii=False).encode()).hexdigest()


def gerar(tabela, mapa, nomes_taco):
    """O conteúdo do medidas.json; junta todos os problemas do mapa antes de desistir."""
    pares = {(a, p) for a, p, _ in tabela}
    alimentos, problemas = {}, []
    for n, nome, alimento, preparo, medidas, padrao in mapa:
        onde = f"linha {n} ({nome})"
        if nome not in nomes_taco:
            problemas.append(f"{onde}: não está na TACO")
        if nome in alimentos:
            problemas.append(f"{onde}: repetido")
        if (alimento, preparo) not in pares:
            problemas.append(f"{onde}: o IBGE não tem {alimento!r} com o preparo {preparo!r}")
            continue
        if len(medidas) > MAXIMO_POR_ALIMENTO:
            problemas.append(f"{onde}: mais de {MAXIMO_POR_ALIMENTO} medidas")
        if len(set(medidas)) != len(medidas):
            problemas.append(f"{onde}: medida repetida")
        lista = []
        for medida in medidas:
            nomes = nomes_no_app(medida)
            if nomes is None:
                problemas.append(f"{onde}: a medida {medida!r} não vai para a tela")
                continue
            gramas = tabela.get((alimento, preparo, medida))
            if gramas is None:
                problemas.append(f"{onde}: o IBGE não tem a medida {medida!r} deste alimento e preparo")
                continue
            item = {"nome": nomes[0], "plural": nomes[1], "g": int(gramas) if gramas == int(gramas) else gramas}
            if medida == padrao:
                item["padrao"] = True
            lista.append(item)
        alimentos[nome] = lista
    if problemas:
        raise SystemExit("problemas no mapa:\n  " + "\n  ".join(problemas))
    return {"fonte": FONTE, "mapa": marca_do_mapa(mapa), "alimentos": dict(sorted(alimentos.items()))}


def escrever(conteudo):
    """Um alimento por linha, para a diferença entre versões ser legível."""
    def curto(v):
        return json.dumps(v, ensure_ascii=False, separators=(",", ":"))

    linhas = [f"  {curto(nome)}:{curto(medidas)}" for nome, medidas in conteudo["alimentos"].items()]
    return (
        "{\n " + f'"fonte":{curto(conteudo["fonte"])},\n "mapa":{curto(conteudo["mapa"])},\n "alimentos":{{\n'
        + ",\n".join(linhas) + "\n }\n}\n"
    )


def ler_planilha(origem):
    import xlrd  # só para ler a planilha: os testes passam as linhas prontas

    if origem is None:
        print("baixando", ZIP_DO_IBGE)
        with urllib.request.urlopen(ZIP_DO_IBGE, timeout=300) as r:
            pacote = zipfile.ZipFile(io.BytesIO(r.read()))
        conteudo = pacote.read(next(n for n in pacote.namelist() if n.endswith(".xls")))
        livro = xlrd.open_workbook(file_contents=conteudo)
    else:
        livro = xlrd.open_workbook(origem)
    aba = livro.sheet_by_index(0)
    return ler_tabela(aba.row_values(r) for r in range(aba.nrows))


def main():
    tabela = ler_planilha(sys.argv[1] if len(sys.argv) > 1 else None)
    print(len(tabela), "medidas na tabela do IBGE")
    mapa = ler_mapa(MAPA.read_text(encoding="utf-8"))
    nomes = {a["nome"] for a in json.loads(TACO.read_text(encoding="utf-8"))}
    conteudo = gerar(tabela, mapa, nomes)
    SAIDA.write_text(escrever(conteudo), encoding="utf-8")
    print(len(conteudo["alimentos"]), "alimentos com medida caseira em", SAIDA)


if __name__ == "__main__":
    main()
