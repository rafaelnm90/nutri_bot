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


def testar_coluna_que_falta_nao_passa():
    sem_sodio = [linha[:7] + linha[8:] for linha in linhas_de_teste()]
    assert gerar_taco.ler_planilha(planilha(sem_sodio)) == []


if __name__ == "__main__":
    for nome, teste in list(globals().items()):
        if nome.startswith("testar_"):
            teste()
            print("ok", nome)
