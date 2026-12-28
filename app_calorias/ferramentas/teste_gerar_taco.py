"""
Testes do gerar_taco.py, com uma planilha montada no formato da oficial da TACO.
O workflow App Calorias: TACO roda antes de gerar a tabela:

    python ferramentas/teste_gerar_taco.py
"""
import io

import pandas as pd

import gerar_taco

# Como na planilha: os nomes em cima da linha da descrição, e "Carboidrato" partido.
CABECALHO = [
    ["", "", "", "", "", "Carbo-", "Fibra", "", "", "", "", "", "Vitamina", ""],
    ["Número do", "", "Energia", "Proteína", "Lipídeos", "idrato", "Alimentar",
     "Sódio", "Cálcio", "Ferro", "Zinco", "Potássio", "C", "RAE"],
    ["Alimento", "Descrição dos alimentos", "(kcal)", "(g)", "(g)", "(g)", "(g)",
     "(mg)", "(mg)", "(mg)", "(mg)", "(mg)", "(mg)", "(mcg)"],
]


def planilha(linhas):
    saida = io.BytesIO()
    pd.DataFrame(linhas).to_excel(saida, header=False, index=False)
    return saida.getvalue()


def linhas_de_teste():
    alimentos = [[i, f"Alimento {i}", 100.0, 2.0, 1.0, 20.0, 3.0, 5, 6, 0.5, 0.4, 300, 7, "Tr"]
                 for i in range(1, 302)]
    reavaliado = [302, "Leite, de vaca, integral", "*", "*", "*", "*", "NA",
                  64, 123, "Tr", 0.4, 133, "", ""]
    return CABECALHO + [["Cereais e derivados"] + [""] * 13] + alimentos + [reavaliado]


def testar_colunas_e_valores():
    alimentos = gerar_taco.ler_planilha(planilha(linhas_de_teste()))
    assert len(alimentos) == 301, len(alimentos)
    primeiro = alimentos[0]
    assert primeiro["categoria"] == "Cereais e derivados", primeiro
    esperado = {"kcal": 100.0, "proteina": 2.0, "gordura": 1.0, "carboidrato": 20.0,
                "fibra": 3.0, "sodio": 5.0, "potassio": 300.0, "vitamina_c": 7.0,
                "vitamina_a": 0.0}
    assert {c: primeiro[c] for c in esperado} == esperado, primeiro


def testar_nome_quebrado_vem_de_outra_aba():
    linhas = linhas_de_teste()
    quebrada = [list(l) for l in linhas]
    quebrada[4][1] = "L"  # o 1o alimento, depois do cabeçalho e da categoria
    saida = io.BytesIO()
    with pd.ExcelWriter(saida) as escritor:
        pd.DataFrame(quebrada).to_excel(escritor, sheet_name="composicao", header=False, index=False)
        pd.DataFrame(linhas).to_excel(escritor, sheet_name="gorduras", header=False, index=False)
    alimentos = gerar_taco.ler_planilha(saida.getvalue())
    assert alimentos[0]["nome"] == "Alimento 1", alimentos[0]


def testar_alimento_sem_energia_fica_de_fora():
    alimentos = gerar_taco.ler_planilha(planilha(linhas_de_teste()))
    assert alimentos and not any(a["nome"].startswith("Leite") for a in alimentos)


def testar_vitamina_a_cai_no_re_e_no_retinol():
    # Na planilha oficial há três colunas: RAE, retinol e RE. Acrescenta as duas depois da RAE.
    extras = [["", ""], ["Retinol", "RE"], ["(mcg)", "(mcg)"]]
    linhas = [list(l) + (extras[i] if i < 3 else ["", ""]) for i, l in enumerate(linhas_de_teste())]
    # Alimentos 1 a 3 (depois do cabeçalho e da categoria): RAE, retinol e RE.
    linhas[4][-3:] = ["", 56.9, ""]
    linhas[5][-3:] = ["NA", "", 10.0]
    linhas[6][-3:] = [90.0, 100.0, 120.0]
    alimentos = gerar_taco.ler_planilha(planilha(linhas))
    assert [a["vitamina_a"] for a in alimentos[:3]] == [56.9, 10.0, 90.0], alimentos[:3]


def testar_nutrientes_sem_dado_ficam_de_fora():
    # Duas colunas a mais: magnésio e niacina (a vitamina B3).
    extras = [["", ""], ["Magnésio", "Niacina"], ["(mg)", "(mg)"], ["", ""]]
    linhas = [list(l) + (extras[i] if i < 4 else [1, 2]) for i, l in enumerate(linhas_de_teste())]
    linhas[4][-2:] = ["Tr", "*"]
    linhas[5][-2:] = ["NA", ""]
    alimentos = gerar_taco.ler_planilha(planilha(linhas))
    assert alimentos[0]["magnesio"] == 0.0 and "vitamina_b3" not in alimentos[0], alimentos[0]
    assert alimentos[1]["magnesio"] == 0.0 and "vitamina_b3" not in alimentos[1], alimentos[1]
    assert alimentos[2]["magnesio"] == 1.0 and alimentos[2]["vitamina_b3"] == 2.0, alimentos[2]


def planilha_do_ibge(linhas):
    titulos = ["CÓDIGO DO ALIMENTO ", "DESCRIÇÃO DO ALIMENTO", "CÓDIGO            DA PREPARAÇÃO ",
               "DESCRIÇÃO DA PREPARAÇÃO", "REFE      RÊNCIA", "MAGNÉSIO (mg)", "MANGANÊS (mg)", "FÓSFORO (mg)", "COBRE (mg)",
               "SELÊNIO (mcg)", "TIAMINA (VITAMINA B1) (mg)", "RIBOFLAVINA (VITAMINA B2) (mg)",
               "NIACINA (VITAMINA B3) (mg)", "EQUIVALENTE DE NIACINA (VITAMINA B3) (mg)",
               "PIRIDOXINA (VITAMINA B6) (mg)", "COBALAMINA (VITAMINA B12) (mcg)",
               "FOLATO (EQUIVALENTE DIETÉTICO DE FOLATO) (mcg)", "VITAMINA D (CALCIFEROL) (mcg)",
               "VITAMINA E (TOTAL DE ALPHA-TOCOPHEROL) (mg)"]
    return planilha([["TABELA DE COMPOSIÇÃO"] + [""] * 18, titulos] + linhas)


def testar_o_ibge_completa_so_o_que_falta():
    ibge = gerar_taco.ler_ibge(planilha_do_ibge(
        [[6300101, "ARROZ (POLIDO)", 99, "NAO SE APLICA", 2, 2.2, "-", 17, 0.01, 7.5, "-", "-", 0.5, 9.9,
          "-", 0, 58, "-", 0.04]],
    ))
    nome, valores = ibge[(6300101, 99)]
    assert nome == "ARROZ (POLIDO)" and "manganes" not in valores and valores["vitamina_b3"] == 0.5, valores
    assert valores["vitamina_b12"] == 0.0 and "vitamina_d" not in valores, valores
    alimentos = [{"nome": "Arroz, tipo 1, cozido", "magnesio": 1.0}]
    mapa = gerar_taco.ler_mapa("Arroz, tipo 1, cozido\t6300101\t99\tARROZ (POLIDO)\tNAO SE APLICA\n")
    gerar_taco.completar(alimentos, ibge, mapa)
    assert alimentos[0]["magnesio"] == 1.0 and alimentos[0]["selenio"] == 7.5, alimentos[0]
    sem_selenio = [{"nome": "Óleo, de soja"}]
    linha = "Óleo, de soja\t6300101\t99\tARROZ (POLIDO)\tNAO SE APLICA\tselenio\n"
    gerar_taco.completar(sem_selenio, ibge, gerar_taco.ler_mapa(linha))
    assert "selenio" not in sem_selenio[0] and sem_selenio[0]["vitamina_b3"] == 0.5, sem_selenio[0]
    for errado in ("Outro nome\t6300101\t99\tARROZ (POLIDO)\t-", "Arroz, tipo 1, cozido\t6300101\t1\tARROZ (POLIDO)\t-",
                   "Arroz, tipo 1, cozido\t6300101\t99\tFEIJAO\t-",
                   "Arroz, tipo 1, cozido\t6300101\t99\tARROZ (POLIDO)\t-\tselenium"):
        try:
            gerar_taco.completar(alimentos, ibge, gerar_taco.ler_mapa(errado))
        except SystemExit:
            continue
        raise AssertionError(f"o par errado passou: {errado}")


def testar_o_traco_do_ndsr_e_zero():
    # Referência 1 (NDSR): o "-" é zero exato. Nas outras, é dado que falta.
    ibge = gerar_taco.ler_ibge(planilha_do_ibge(
        [[8000101, "BANANA", 99, "NAO SE APLICA", 1, 27, "-", 22, 0.08, 1.0, 0.03, 0.07, 0.6, 0.9,
          0.4, "-", 20, "-", 0.1],
         [8000201, "PAO", 99, "NAO SE APLICA", 2, 25, 0.5, 90, 0.1, 17, 0.1, 0.03, 3.0, 4.0,
          0.05, "-", 40, "-", 0.3]],
    ))
    banana = ibge[(8000101, 99)][1]
    assert banana["vitamina_b12"] == 0.0 and banana["vitamina_d"] == 0.0 and banana["manganes"] == 0.0, banana
    pao = ibge[(8000201, 99)][1]
    assert "vitamina_b12" not in pao and "vitamina_d" not in pao, pao


def testar_a_b6_vale_o_total_do_ibge():
    # A TACO mede só uma parte da B6: o traço dela não é zero, e o total do IBGE vale mais.
    extras = [["", ""], ["Piridoxina", "Niacina"], ["(mg)", "(mg)"], ["", ""]]
    linhas = [list(l) + (extras[i] if i < 4 else ["Tr", "Tr"]) for i, l in enumerate(linhas_de_teste())]
    linhas[5][-2:] = [0.05, 1.0]
    linhas[6][-2:] = ["NA", 1.0]
    alimentos = gerar_taco.ler_planilha(planilha(linhas))
    traco, medido, nao_se_aplica = alimentos[:3]
    assert "vitamina_b6" not in traco and traco["vitamina_b3"] == 0.0, traco
    assert medido["vitamina_b6"] == 0.05 and nao_se_aplica["vitamina_b6"] == 0.0, (medido, nao_se_aplica)
    ibge = gerar_taco.ler_ibge(planilha_do_ibge(
        [[6300101, "ARROZ (POLIDO)", 99, "NAO SE APLICA", 2, 2.2, "-", 17, 0.01, 7.5, "-", "-", 0.5, 9.9,
          0.6, 0, 58, "-", 0.04]],
    ))
    mapa = gerar_taco.ler_mapa("".join(
        f"Alimento {i}\t6300101\t99\tARROZ (POLIDO)\tNAO SE APLICA\n" for i in (1, 2)
    ))
    gerar_taco.completar(alimentos, ibge, mapa)
    assert [a.get("vitamina_b6") for a in alimentos[:4]] == [0.6, 0.6, 0.0, None], alimentos[:4]
    # Nos outros nutrientes, o dado da TACO continua valendo.
    assert medido["vitamina_b3"] == 1.0, medido


def testar_os_erros_da_taco_saem():
    # Um alimento por nome de SEM_NA_TACO, cada um com os campos que saem e o folato, que fica.
    todos = [{"nome": nome, "folato": 5.0, **{campo: 1.0 for campo in campos}}
             for nome, campos in gerar_taco.SEM_NA_TACO.items()]
    mamao = next(a for a in todos if a["nome"] == "Mamão, Formosa, cru")
    cerveja = next(a for a in todos if a["nome"] == "Cerveja, pilsen 2")
    assert "cobre" in mamao and "vitamina_b3" in cerveja, (mamao, cerveja)
    gerar_taco.tirar_erros_da_taco(todos)
    for a in todos:
        assert a == {"nome": a["nome"], "folato": 5.0}, a
    try:
        gerar_taco.tirar_erros_da_taco(todos[1:])
    except SystemExit:
        return
    raise AssertionError("o nome que sumiu da TACO passou")


def testar_b12_zero_nos_vegetais():
    alimentos = [{"nome": "Arroz"}, {"nome": "Feijão", "vitamina_b12": 0.0}, {"nome": "Frango"}]
    vegetais = gerar_taco.ler_vegetais("# comentário\nArroz\n\nFeijão\n")
    gerar_taco.zerar_b12_dos_vegetais(alimentos, vegetais)
    assert alimentos == [{"nome": "Arroz", "vitamina_b12": 0.0}, {"nome": "Feijão", "vitamina_b12": 0.0},
                         {"nome": "Frango"}], alimentos
    for errado, motivo in (({"Jiló"}, "nome fora da TACO"), ({"Arroz"}, "B12 na tabela")):
        com_b12 = [{"nome": "Arroz", "vitamina_b12": 0.2}]
        try:
            gerar_taco.zerar_b12_dos_vegetais(com_b12, errado)
        except SystemExit:
            continue
        raise AssertionError(f"passou: {motivo}")


def testar_coluna_que_falta_nao_passa():
    sem_sodio = [linha[:7] + linha[8:] for linha in linhas_de_teste()]
    assert gerar_taco.ler_planilha(planilha(sem_sodio)) == []


if __name__ == "__main__":
    for nome, teste in list(globals().items()):
        if nome.startswith("testar_"):
            teste()
            print("ok", nome)
