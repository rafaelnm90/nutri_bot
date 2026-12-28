"""
Instala o app num emulador já ligado, percorre as telas e tira fotos delas, para
conferir o visual (a sessão na nuvem não roda Android): monta a jornada e fotografa
o cartão dela, e pede uma sugestão ao Gemini com uma chave falsa, para conferir que o
pedido chega lá. Com o APK_NOVO (o mesmo app com versão 1.2), confere que o app acha a
versão nova numa lista local, baixa e instala por cima. Com o APK_ANTIGO (o app da main), antes
de tudo confere que instalar o novo por cima dele não perde o que foi lançado (o banco muda de
versão). Falha se o app fechar sozinho, se o lançamento sumir, se o pedido nem chegar ao Gemini
ou se a atualização não acontecer. Usado pelo workflow App Calorias: Telas.

    python ferramentas/telas.py APK PASTA [APK_NOVO [APK_ANTIGO]]
"""
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
import xml.etree.ElementTree as ET

PACOTE = "com.rafaelnm90.calorias"


def adb(*args):
    return subprocess.run(["adb", *args], check=True, capture_output=True, timeout=180).stdout


def tela():
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/tela.xml")
        xml = adb("exec-out", "cat", "/sdcard/tela.xml")
        if xml.startswith(b"<?xml"):
            return ET.fromstring(xml)
        time.sleep(2)
    raise SystemExit("não consegui ler a tela")


def limites(no):
    return tuple(map(int, re.findall(r"\d+", no.get("bounds"))))


def achar(arvore, texto, so_texto=False):
    for no in arvore.iter("node"):
        campos = (no.get("text"),) if so_texto else (no.get("text"), no.get("content-desc"))
        if texto in campos:
            return no
    return None


def tocar_no(no):
    x1, y1, x2, y2 = limites(no)
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)


def tocar(texto, rolagens=8, so_texto=False):
    """so_texto: não casa a descrição de um ícone (o "Adicionar" do botão, não o das linhas)."""
    for _ in range(rolagens + 1):
        no = achar(tela(), texto, so_texto)
        if no is not None:
            tocar_no(no)
            return
        rolar()
    raise SystemExit(f"não achei {texto!r} na tela")


def rolar(para_cima=False):
    de, ate = ("700", "1700") if para_cima else ("1700", "700")
    adb("shell", "input", "swipe", "540", de, "540", ate, "800")
    time.sleep(1.5)


def subir_ate(texto, rolagens=30):
    """Arrasta para cima até [texto] aparecer e devolve o nó dele, sem tocar."""
    for _ in range(rolagens + 1):
        no = achar(tela(), texto)
        if no is not None:
            return no
        rolar(para_cima=True)
    raise SystemExit(f"não achei {texto!r} subindo a tela")


def tocar_subindo(texto, rolagens=30):
    """Para o que ficou acima depois de fotografar a tela inteira."""
    tocar_no(subir_ate(texto, rolagens))


def subir_ate_o_alto(vezes=20):
    """Arrasta para cima até a tela parar de mudar, que é o alto dela."""
    anterior = None
    for _ in range(vezes):
        atual = ET.tostring(tela())
        if atual == anterior:
            return
        anterior = atual
        rolar(para_cima=True)


def levar_para_o_alto(texto):
    """Arrasta até [texto] ficar perto do alto, para o que abriu embaixo dele sair na foto."""
    no = achar(tela(), texto)
    if no is None:
        return
    sobe = limites(no)[1] - 400
    if sobe > 100:
        # Devagar para não dar impulso, e começando acima das barras de baixo.
        adb("shell", "input", "swipe", "540", "1700", "540", str(max(1700 - sobe, 300)), "1500")
        time.sleep(1.5)


def foto(pasta, nome):
    with open(os.path.join(pasta, f"{nome}.png"), "wb") as saida:
        saida.write(adb("exec-out", "screencap", "-p"))
    print("foto", nome)


def fotografar_rolando(pasta, prefixo, paginas=35):
    """Uma foto por página, até o fim da tela (quando a rolagem não muda mais nada)."""
    anterior = None
    for i in range(1, paginas + 1):
        atual = ET.tostring(tela())
        if atual == anterior:
            return
        anterior = atual
        foto(pasta, f"{prefixo}-{i:02d}")
        rolar()


def teclado_aberto():
    return b"mInputShown=true" in adb("shell", "dumpsys", "input_method")


def fechar_teclado():
    if teclado_aberto():
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)


def limpar_busca():
    """Depois de lançar um item, a busca já se limpa sozinha e o "Limpar" some."""
    if achar(tela(), "Limpar") is not None:
        tocar("Limpar")


def buscar_alimento(termo):
    """Na tela de adicionar: limpa o campo, digita o termo e esconde o teclado."""
    limpar_busca()
    campos = [n for n in tela().iter("node") if n.get("class") == "android.widget.EditText"]
    if not campos:
        raise SystemExit("não achei o campo de busca")
    tocar_no(campos[0])
    adb("shell", "input", "text", termo)
    time.sleep(2)
    fechar_teclado()


def adicionar_da_busca(pasta, nome, foto_da_quantidade=None):
    tocar(nome)
    if foto_da_quantidade:
        foto(pasta, foto_da_quantidade)
    tocar("Adicionar", so_texto=True)


def quadro():
    """Os textos da tela e os números escritos nos campos."""
    nos = list(tela().iter("node"))
    textos = [n.get("text") or "" for n in nos]
    campos = [re.sub(r"\D", "", n.get("text") or "") for n in nos if n.get("class") == "android.widget.EditText"]
    return textos, campos


def conferir_o_botao_de_mais(medida):
    """O + fica à direita do nome da medida. Espremido, ele cai em cima do nome: o Android dá ao
    botão uma área de toque mínima mesmo quando nada dele aparece."""
    arvore = tela()
    nome, mais = achar(arvore, medida, so_texto=True), achar(arvore, "Mais meia medida")
    if nome is None or mais is None or limites(mais)[0] < limites(nome)[2] - 5:
        raise SystemExit(f"o + da medida sumiu ao lado de {medida!r}")


def conferir_a_medida_caseira(pasta):
    """
    O pão francês abre em 1 unidade (50 g), o + leva a 2, e o número digitado depois substitui o
    da medida. No açúcar, o + não some ao lado do nome comprido. Sai sem lançar nada.
    """
    buscar_alimento("frances")
    foto(pasta, "05b-busca-pao")
    tocar("Pão, trigo, francês")
    fechar_teclado()
    textos, campos = quadro()
    if "1 unidade" not in textos or "50" not in campos:
        raise SystemExit(f"o pão francês não abriu em 1 unidade de 50 g: {campos} {textos}")
    tocar("Mais meia medida")
    tocar("Mais meia medida")
    textos, campos = quadro()
    if "2 unidades" not in textos or "100" not in campos:
        raise SystemExit(f"o + da medida não chegou a 2 unidades: {campos} {textos}")
    foto(pasta, "05c-medida-caseira")
    adb("shell", "input", "text", "80")
    time.sleep(2)
    textos, campos = quadro()
    if "80" not in campos or "2 unidades" in textos:
        raise SystemExit(f"o número digitado não substituiu o da medida: {campos} {textos}")
    fechar_teclado()
    tocar("Cancelar")

    buscar_alimento("acucar")
    tocar("Açúcar, refinado")
    fechar_teclado()
    tocar("colher de sobremesa · 16 g")
    conferir_o_botao_de_mais("1 colher de sobremesa")
    tocar("Mais meia medida")
    tocar("Mais meia medida")
    conferir_o_botao_de_mais("2 colheres de sobremesa")
    textos, campos = quadro()
    if "2 colheres de sobremesa" not in textos or "32" not in campos:
        raise SystemExit(f"o + não chegou a 2 colheres de sobremesa: {campos} {textos}")
    foto(pasta, "05d-medida-nome-longo")
    tocar("Cancelar")


def fotografar_nutrientes(pasta):
    """O cartão Nutrientes aberto e, depois, também com os Minerais e as Vitaminas abertos."""
    # O cartão fica embaixo das refeições: a busca começa do alto e desce até ele.
    subir_ate_o_alto()
    tocar("Ver ▾", rolagens=12)
    levar_para_o_alto("🔬 Nutrientes")
    foto(pasta, "10-nutrientes")
    tocar("Minerais")
    tocar("Vitaminas", rolagens=12)
    subir_ate("🔬 Nutrientes")
    levar_para_o_alto("🔬 Nutrientes")
    fotografar_rolando(pasta, "11-nutrientes-abertos", paginas=6)


def fotografar_contagem(pasta):
    """A busca com o cozido na frente, o aviso do peso cru, o óleo e o Diário com o que foi lançado."""
    tocar("Diário")
    # O "+" do cartão do Almoço; na hora do almoço, o botão fixo embaixo tem o mesmo texto e faz o mesmo.
    tocar("Adicionar ao Almoço")
    foto(pasta, "05-adicionar")
    conferir_a_medida_caseira(pasta)
    buscar_alimento("arroz")
    foto(pasta, "06-busca-arroz")
    adicionar_da_busca(pasta, "Arroz, tipo 1, cru", "07-quantidade-cru")
    buscar_alimento("bolo")
    adicionar_da_busca(pasta, "Bolo, pronto, chocolate")
    limpar_busca()
    tocar("🫒 Óleo, manteiga ou sal do preparo")
    foto(pasta, "08-gordura")
    tocar("Azeite")
    tocar("Adicionar", so_texto=True)
    # O rodapé conta o que foi lançado e quanto ainda falta no dia.
    foto(pasta, "08b-rodape-de-adicionar")
    tocar("Pronto")
    # O Diário guarda a rolagem: sobe ao alto e fotografa o dia inteiro, com o lançado.
    subir_ate_o_alto()
    fotografar_rolando(pasta, "09-diario-lancado", paginas=8)
    fotografar_nutrientes(pasta)
    fotografar_o_mais_dos_recentes(pasta)
    fotografar_a_semana(pasta)


def lancar_pelo_mais(nome):
    """O "+" de um recente: a descrição dele é "Lançar nome, quantidade". Procura do alto."""
    subir_ate_o_alto()
    for _ in range(9):
        no = next((n for n in tela().iter("node") if (n.get("content-desc") or "").startswith(f"Lançar {nome}, ")), None)
        if no is not None:
            tocar_no(no)
            return
        rolar()
    raise SystemExit(f"não achei o + de {nome!r}")


def fotografar_o_mais_dos_recentes(pasta):
    """
    Ontem com três refeições lançadas pelo "+" dos recentes, sem abrir a quantidade, e o
    "Desfazer" tirando um lançamento de cada vez.
    """
    subir_ate_o_alto()
    tocar("Dia anterior")
    for refeicao, nome in (
        ("ao Café da manhã", "Bolo, pronto, chocolate"),
        ("ao Almoço", "Arroz, tipo 1, cru"),
    ):
        subir_ate_o_alto()
        tocar(f"Adicionar {refeicao}")
        lancar_pelo_mais(nome)
        tocar("Pronto")
    subir_ate_o_alto()
    tocar("Adicionar ao Jantar")
    foto(pasta, "12-recentes")
    lancar_pelo_mais("Azeite, de oliva, extra virgem")
    lancar_pelo_mais("Bolo, pronto, chocolate")
    if achar(tela(), "2 itens adicionados") is None:
        raise SystemExit("o + dos recentes não lançou os dois")
    foto(pasta, "12b-lancado-pelo-mais")
    tocar("Desfazer")
    if achar(tela(), "1 item adicionado") is None or achar(tela(), "Desfazer") is None:
        raise SystemExit("o Desfazer não tirou só o último, ou sumiu com o anterior ainda lá")
    tocar("Pronto")
    subir_ate_o_alto()
    tocar("Próximo dia")


def fotografar_a_semana(pasta):
    """O cartão Nutrientes na média de 7 dias (só ontem conta) e a janela de um nutriente."""
    subir_ate_o_alto()
    for _ in range(12):
        if achar(tela(), "🔬 Nutrientes") is not None:
            break
        rolar()
    # Com o título no alto, o cartão aberto mostra a escolha logo abaixo; fechado, o toque o abre.
    levar_para_o_alto("🔬 Nutrientes")
    if achar(tela(), "Média de 7 dias") is None:
        tocar("🔬 Nutrientes")
    tocar("Média de 7 dias")
    levar_para_o_alto("🔬 Nutrientes")
    foto(pasta, "11b-media-7-dias")
    tocar("🌾 Fibras")
    if achar(tela(), "De onde veio (parte do total)") is None:
        raise SystemExit("o toque no nutriente não abriu a janela")
    foto(pasta, "11c-de-onde-veio")
    tocar("Fechar", so_texto=True)
    tocar("🧂 Sódio")
    foto(pasta, "11d-de-onde-veio-sodio")
    tocar("Fechar", so_texto=True)


def registrar_peso(kg, dias_antes=0):
    """Na aba Peso: volta os dias pedidos e salva o peso."""
    for _ in range(dias_antes):
        tocar("Dia anterior do peso")
    campos = [n for n in tela().iter("node") if n.get("class") == "android.widget.EditText"]
    if not campos:
        raise SystemExit("não achei o campo do peso")
    tocar_no(campos[0])
    adb("shell", "input", "text", kg)
    time.sleep(1)
    fechar_teclado()
    tocar("Salvar", so_texto=True)


def fotografar_peso(pasta):
    """Dois pesos em dias diferentes, para a semana, o gráfico e o histórico aparecerem."""
    tocar("Peso", so_texto=True)
    registrar_peso("82.4", dias_antes=3)
    registrar_peso("81.6")
    fotografar_rolando(pasta, "13-peso")
    # O cartão "Sua semana" com a explicação da meta de exercício aberta.
    tocar_subindo("Sobre a meta de exercício ▾")
    subir_ate("📅 Sua semana")
    levar_para_o_alto("📅 Sua semana")
    foto(pasta, "13b-sua-semana")


def exigir_o_aviso_de_sair(pasta, nome, onde):
    if achar(tela(), "Sair sem salvar?") is None:
        raise SystemExit(f"{onde} com mudança não salva não perguntou antes")
    foto(pasta, nome)
    tocar("Sair sem salvar")


def conferir_que_pergunta_antes_de_sair(pasta):
    """Montagem da jornada ou Ajustes com algo não salvo: sair pergunta antes."""
    tocar("Ajustes")
    tocar("Montar a jornada")
    tocar("Manter o peso")
    adb("shell", "input", "keyevent", "4")
    time.sleep(2)
    exigir_o_aviso_de_sair(pasta, "14-sair-da-montagem", "o voltar na montagem")
    tocar("Chave")
    adb("shell", "input", "text", "x")
    time.sleep(1)
    fechar_teclado()
    tocar("Diário", rolagens=0)
    exigir_o_aviso_de_sair(pasta, "15-sair-dos-ajustes", "trocar de aba nos Ajustes")


def agua_no_resumo(rolagens=8):
    """O "X / Y ml" do resumo, que o cartão da jornada empurra para baixo da primeira tela."""
    for _ in range(rolagens + 1):
        for no in tela().iter("node"):
            if re.match(r"\S+ [\d.]+ / [\d.]+ ml", no.get("text") or ""):
                return no.get("text")
        rolar()
    raise SystemExit("não achei a água no resumo")


def anotar_copo_pelo_aviso(pasta):
    """O "+ 1 copo" do aviso de água: o receptor anota o copo sem passar pela tela."""
    # O receptor não é exportado: só o root do emulador o chama por fora.
    adb("root")
    adb("wait-for-device")
    time.sleep(5)
    antes = agua_no_resumo()
    adb("shell", "am", "broadcast", "-n", f"{PACOTE}/.CopoDeAgua")
    time.sleep(3)
    depois = agua_no_resumo()
    print("água:", antes, "->", depois)
    if antes == depois:
        raise SystemExit("o + 1 copo do aviso não anotou a água")
    foto(pasta, "16-copo-pelo-aviso")


def fotografar_resumo_com_perfil(pasta):
    """Com a altura (o peso vem da aba Peso), o resumo mostra o basal nas Gastas."""
    tocar("Ajustes")
    # Enquanto falta a altura, o quadro "Perfil" dos Ajustes já abre sozinho.
    tocar("Altura")
    adb("shell", "input", "text", "175")
    time.sleep(1)
    fechar_teclado()
    tocar("Salvar", so_texto=True)
    tocar("Diário")
    for _ in range(9):
        textos = [n.get("text") or "" for n in tela().iter("node")]
        if any(t.startswith("🔥 Gastas: ") for t in textos):
            break
        rolar()
    else:
        raise SystemExit("o resumo com o perfil preenchido não mostrou o basal")
    print(next(t for t in textos if t.startswith("🔥 Gastas: ")))
    foto(pasta, "17-resumo-com-basal")


def esperar(condicao, o_que, limite=90):
    for _ in range(limite // 3):
        achado = condicao()
        # Um nó do XML sem filhos vale False: o "if achado" não serve para ele.
        if achado is not None and achado is not False:
            return achado
        time.sleep(3)
    raise SystemExit(f"esperei e não veio: {o_que}")


def botao_do_instalador():
    """O "Update" do instalador do Android: o botão principal do quadro dele. O identificador
    muda com o instalador (android:id/button1 ou o dele), o final não."""
    for no in tela().iter("node"):
        if "packageinstaller" in no.get("package", "") and no.get("resource-id", "").endswith(":id/button1"):
            return no
    return None


def botao_da_versao_baixada():
    """Nos Ajustes, o "Atualizar para a 1.2", logo acima do "Procurar atualização"."""
    if achar(tela(), "Procurando…") is not None:
        return False
    if achar(tela(), "Atualizar para a 1.2", so_texto=True) is None:
        rolar(para_cima=True)
    return achar(tela(), "Atualizar para a 1.2", so_texto=True) is not None


def descrever_a_tela():
    for no in tela().iter("node"):
        texto, ident = no.get("text"), no.get("resource-id") or ""
        if texto or ident.startswith("android:id/"):
            print("  na tela:", no.get("package"), ident, texto)
    log = adb("logcat", "-d").decode(errors="replace").splitlines()
    do_instalador = [l for l in log if re.search("packageinstaller|InstallSt|PackageInstaller|calorias", l, re.I)]
    print("\n".join(do_instalador[-40:]))


def versao_instalada():
    dados = adb("shell", "dumpsys", "package", PACOTE).decode(errors="replace")
    return re.search(r"versionCode=(\d+)", dados).group(1)


def conferir_a_atualizacao(pasta, apk_novo):
    """O app acha a 1.2 numa lista local de releases, baixa, confere e instala por cima."""
    versoes = tempfile.mkdtemp()
    nome = "Calorias-1.2.apk"
    shutil.copy(apk_novo, os.path.join(versoes, nome))
    with open(os.path.join(versoes, nome), "rb") as arquivo:
        dados = arquivo.read()
    base = "http://10.0.2.2:8000/"
    release = {
        "tag_name": "calorias-v1.2", "draft": False, "prerelease": False,
        "assets": [{
            "name": nome, "state": "uploaded", "size": len(dados),
            "digest": "sha256:" + hashlib.sha256(dados).hexdigest(), "browser_download_url": base + nome,
        }],
    }
    with open(os.path.join(versoes, "releases.json"), "w") as saida:
        # A release do bot fica de fora.
        json.dump([{"tag_name": "v9.9", "assets": []}, release], saida)
    def servir():
        return subprocess.Popen(
            [sys.executable, "-m", "http.server", "8000", "--directory", versoes],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        )

    servidor = servir()
    try:
        adb("shell", "am", "force-stop", PACOTE)
        adb("shell", f"run-as {PACOTE} sh -c 'mkdir -p files && echo {base}releases.json > files/url_de_versoes'")
        adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
        esperar(lambda: achar(tela(), "Atualizar", so_texto=True) is not None, "o quadro da versão nova")
        foto(pasta, "18-atualizacao-pronta")
        # Sem o servidor, o "Procurar atualização" não pode esconder a versão já baixada.
        servidor.terminate()
        servidor.wait()
        tocar("Ajustes", rolagens=0)
        tocar("Procurar atualização", rolagens=30, so_texto=True)
        esperar(botao_da_versao_baixada, "a versão baixada de volta depois da busca sem servidor", limite=60)
        servidor = servir()
        tocar("Diário", rolagens=0)
        # Sem a permissão, o app explica antes de abrir a tela do Android.
        tocar("Atualizar", rolagens=0, so_texto=True)
        if achar(tela(), "Permitir a atualização") is None:
            raise SystemExit("sem a permissão de instalar, o app não explicou")
        foto(pasta, "19-permissao")
        tocar("Cancelar", rolagens=0)
        adb("shell", "appops", "set", PACOTE, "REQUEST_INSTALL_PACKAGES", "allow")
        # O Android fecha o app, um instante depois, quando essa permissão muda: reabre do zero
        # para o toque não cair no meio do fechamento.
        time.sleep(3)
        adb("shell", "am", "force-stop", PACOTE)
        adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
        esperar(lambda: achar(tela(), "Atualizar", so_texto=True) is not None, "o quadro depois da permissão")
        tocar("Atualizar", rolagens=0, so_texto=True)
        botao = esperar(botao_do_instalador, "o instalador do Android")
        foto(pasta, "20-instalador")
        tocar_no(botao)
        esperar(lambda: versao_instalada() == "2", "a 1.2 instalada", limite=120)
        print("atualizou para a versão", versao_instalada())
        adb("shell", "input", "keyevent", "3")
        time.sleep(2)
        adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
        time.sleep(5)
        tocar("Ajustes", rolagens=0)
        for _ in range(15):
            if achar(tela(), "Versão 1.2") is not None:
                break
            rolar()
        else:
            raise SystemExit("os Ajustes não mostraram a versão 1.2")
        tocar("Procurar atualização", rolagens=3, so_texto=True)
        esperar(lambda: achar(tela(), "Você já está na versão mais nova.") is not None, "o aviso de em dia")
        foto(pasta, "21-versao-nova")
    except SystemExit:
        # Para saber o que aconteceu: a tela e o que o Android registrou do instalador.
        foto(pasta, "99-falha")
        descrever_a_tela()
        raise
    finally:
        servidor.terminate()


def pedir_ao_gemini_com_chave_falsa(pasta):
    """O Gemini de verdade recusa a chave: se vier outro erro, o pedido do app não chegou nele."""
    tocar("Ajustes")
    tocar("Chave")
    adb("shell", "input", "text", "chave-de-teste-sem-valor")
    time.sleep(1)
    fechar_teclado()
    tocar("Salvar")
    # Com a chave salva, o quadro dela vira "Chave cadastrada" com o "Trocar".
    foto(pasta, "04a-chave-cadastrada")
    tocar("Diário")
    # O "Sugerir refeição" fica depois das refeições e dos Nutrientes.
    tocar("Sugerir refeição")
    for _ in range(45):
        arvore = tela()
        if achar(arvore, "OK") is not None:
            break
        time.sleep(2)
    foto(pasta, "04-gemini-chave-falsa")
    textos = " | ".join(n.get("text") for n in arvore.iter("node") if n.get("text"))
    print("diálogo:", textos[-600:])
    if "recusou a chave" not in textos:
        raise SystemExit("o pedido ao Gemini não voltou como chave recusada")


def abrir_do_zero():
    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(8)


def conferir_que_a_atualizacao_guarda_o_diario(pasta, apk_antigo, apk):
    """Lança um item no app da main, instala o novo por cima e procura o item no diário."""
    adb("install", "-r", apk_antigo)
    adb("shell", "pm", "grant", PACOTE, "android.permission.POST_NOTIFICATIONS")
    abrir_do_zero()
    tocar("Adicionar ao Almoço")
    buscar_alimento("feijao")
    adicionar_da_busca(pasta, "Feijão, carioca, cozido")
    adb("install", "-r", apk)
    abrir_do_zero()
    for _ in range(9):
        if achar(tela(), "Feijão, carioca, cozido") is not None:
            break
        rolar()
    else:
        foto(pasta, "99-falha")
        raise SystemExit("o lançamento sumiu depois de atualizar o app")
    foto(pasta, "00-diario-depois-de-atualizar")
    conferir_que_nao_fechou()
    adb("uninstall", PACOTE)


def conferir_que_nao_fechou():
    log = adb("logcat", "-d", "-s", "AndroidRuntime:E").decode(errors="replace")
    if "FATAL EXCEPTION" in log:
        print(log[-6000:])
        raise SystemExit("o app fechou sozinho")


def main():
    apk, pasta = sys.argv[1], sys.argv[2]
    apk_novo = sys.argv[3] if len(sys.argv) > 3 else None
    apk_antigo = sys.argv[4] if len(sys.argv) > 4 else None
    os.makedirs(pasta, exist_ok=True)
    # A largura do celular do Rafael (uns 379 dp) com letra grande (ele usa a normal): o que
    # couber aqui cabe no dele.
    adb("shell", "wm", "density", "456")
    adb("shell", "settings", "put", "system", "font_scale", "1.3")
    adb("logcat", "-c")
    if apk_antigo:
        conferir_que_a_atualizacao_guarda_o_diario(pasta, apk_antigo, apk)
    adb("install", "-r", apk)
    adb("shell", "pm", "grant", PACOTE, "android.permission.POST_NOTIFICATIONS")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(8)
    foto(pasta, "01-diario")

    tocar("Ajustes")
    fotografar_rolando(pasta, "02-ajustes")
    # Os quadros abrem no toque: a foto de um deles aberto.
    tocar_subindo("Objetivo e fase")
    levar_para_o_alto("Objetivo e fase")
    fotografar_rolando(pasta, "02b-ajustes-objetivo", paginas=2)

    # A montagem da jornada tem as outras opções de escolha: liga o interruptor dela e abre.
    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    tocar("Ajustes")
    for _ in range(12):
        arvore = tela()
        titulo = achar(arvore, "Jornada de hábitos")
        if titulo is not None:
            meio = sum(limites(titulo)[1::2]) / 2
            chaves = [n for n in arvore.iter("node") if n.get("checkable") == "true"]
            perto = [n for n in chaves if abs(sum(limites(n)[1::2]) / 2 - meio) < 250]
            if perto:
                tocar_no(min(perto, key=lambda n: abs(sum(limites(n)[1::2]) / 2 - meio)))
                break
        rolar()
    else:
        raise SystemExit("não achei o interruptor da jornada")
    tocar("Montar a jornada")
    fotografar_rolando(pasta, "03-jornada")
    # Um "Por quê e fontes" aberto, o do primeiro hábito.
    subir_ate_o_alto()
    tocar("Por quê e fontes ▾", rolagens=15)
    levar_para_o_alto("Fechar ▴")
    foto(pasta, "03a-jornada-por-que")
    # Responde o que falta, começa e fotografa o cartão da jornada no Diário.
    tocar_subindo("Não, nenhum desses")
    # A montagem é longa: o cigarro fica a várias rolagens. O botão de começar é fixo embaixo.
    tocar("Vou parar", rolagens=15)
    tocar("Começar a jornada", rolagens=0)
    foto(pasta, "03b-cartao-jornada-01")
    rolar()
    foto(pasta, "03b-cartao-jornada-02")
    # O cartão é curto; a meta, a legenda e as trocas ficam atrás de "Detalhes".
    subir_ate_o_alto()
    tocar("Detalhes ▾")
    foto(pasta, "03c-cartao-jornada-detalhes-01")
    levar_para_o_alto("Fechar ▴")
    foto(pasta, "03c-cartao-jornada-detalhes-02")

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    conferir_que_pergunta_antes_de_sair(pasta)

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    pedir_ao_gemini_com_chave_falsa(pasta)

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    fotografar_contagem(pasta)
    fotografar_peso(pasta)

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    anotar_copo_pelo_aviso(pasta)

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    fotografar_resumo_com_perfil(pasta)

    if apk_novo:
        conferir_a_atualizacao(pasta, apk_novo)

    conferir_que_nao_fechou()


if __name__ == "__main__":
    main()
