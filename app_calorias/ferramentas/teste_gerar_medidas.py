"""
Testes do gerar_medidas.py, com linhas montadas como as da planilha de banco de dados do IBGE
(sem precisar do xlrd):

    python ferramentas/teste_gerar_medidas.py
"""
import json

import gerar_medidas as g


def linha(alimento, preparo, medida, gramas, codigo="6300101.0"):
    return [codigo, alimento, "99.0", preparo, "1.0", medida, "1.0", medida, gramas, "1.0", "ref"]


LINHAS = [
    ["PESQUISA DE ORÇAMENTOS FAMILIARES 2008-2009"] + [""] * 10,
    linha("PAO DE SAL", "NAO SE APLICA", "UNIDADE", 50.0),
    linha("PAO DE SAL", "NAO SE APLICA", "FATIA", "25.0"),
    linha("PAO DE SAL", "NAO SE APLICA", "PORCAO", 50.0),
    linha("ARROZ  (POLIDO) ", "NAO SE APLICA", "COLHER DE SOPA", 25.0),
    linha("CAFE", "NAO SE APLICA", "LATA (350 ML)", 350.0),
    ["Fonte: IBGE"] + [""] * 10,
]
TABELA = g.ler_tabela(LINHAS)
NOMES = {"Pão, trigo, francês", "Arroz, tipo 1, cozido", "Café, infusão 10%"}


def mapa(*linhas):
    return g.ler_mapa("# comentário\n" + "\n".join("\t".join(l) for l in linhas) + "\n")


def falha(funcao, texto):
    try:
        funcao()
    except SystemExit as e:
        assert texto in str(e), f"esperava {texto!r} em {e}"
        return
    raise AssertionError(f"esperava falhar com {texto!r}")


def teste_le_a_tabela():
    assert TABELA[("PAO DE SAL", "NAO SE APLICA", "FATIA")] == 25.0
    assert TABELA[("ARROZ (POLIDO)", "NAO SE APLICA", "COLHER DE SOPA")] == 25.0
    assert len(TABELA) == 5  # sem o título e o rodapé


def teste_gera_com_os_gramas_do_ibge():
    c = g.gerar(TABELA, mapa(
        ["Pão, trigo, francês", "PAO DE SAL", "NAO SE APLICA", "*UNIDADE, FATIA"],
        ["Café, infusão 10%", "CAFE", "NAO SE APLICA", "LATA (350 ML)"],
    ), NOMES)
    assert c["alimentos"]["Pão, trigo, francês"] == [
        {"nome": "unidade", "plural": "unidades", "g": 50, "padrao": True},
        {"nome": "fatia", "plural": "fatias", "g": 25},
    ]
    assert c["alimentos"]["Café, infusão 10%"] == [{"nome": "lata (350 ml)", "plural": "latas (350 ml)", "g": 350}]
    assert json.loads(g.escrever(c)) == c


def teste_recusa_o_que_nao_existe():
    falha(lambda: g.gerar(TABELA, mapa(["Pão, de ló", "PAO DE SAL", "NAO SE APLICA", "UNIDADE"]), NOMES), "não está na TACO")
    falha(lambda: g.gerar(TABELA, mapa(["Pão, trigo, francês", "PAO", "NAO SE APLICA", "UNIDADE"]), NOMES), "não tem 'PAO'")
    falha(lambda: g.gerar(TABELA, mapa(["Pão, trigo, francês", "PAO DE SAL", "NAO SE APLICA", "CONCHA"]), NOMES), "não tem a medida")
    falha(lambda: g.gerar(TABELA, mapa(["Pão, trigo, francês", "PAO DE SAL", "NAO SE APLICA", "PORCAO"]), NOMES), "não vai para a tela")
    falha(lambda: mapa(["Pão, trigo, francês", "PAO DE SAL", "NAO SE APLICA", "*UNIDADE, *FATIA"]), "duas medidas com *")
    falha(lambda: mapa(["Pão, trigo, francês", "PAO DE SAL", "UNIDADE"]), "4 colunas")


if __name__ == "__main__":
    for nome, teste in list(globals().items()):
        if nome.startswith("teste_"):
            teste()
            print("ok", nome)
