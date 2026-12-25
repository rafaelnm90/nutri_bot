"""
Instala o app num emulador já ligado, percorre as telas e tira fotos delas, para
conferir o visual (a sessão na nuvem não roda Android), e pede uma sugestão ao
Gemini com uma chave falsa, para conferir que o pedido chega lá. Falha se o app
fechar sozinho ou se o pedido nem chegar ao Gemini. Usado pelo workflow App
Calorias: Telas.

    python ferramentas/telas.py APK PASTA
"""
import os
import re
import subprocess
import sys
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


def achar(arvore, texto):
    for no in arvore.iter("node"):
        if texto in (no.get("text"), no.get("content-desc")):
            return no
    return None


def tocar_no(no):
    x1, y1, x2, y2 = limites(no)
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(2)


def tocar(texto, rolagens=8):
    for _ in range(rolagens + 1):
        no = achar(tela(), texto)
        if no is not None:
            tocar_no(no)
            return
        rolar()
    raise SystemExit(f"não achei {texto!r} na tela")


def rolar():
    adb("shell", "input", "swipe", "540", "1700", "540", "700", "800")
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


def pedir_ao_gemini_com_chave_falsa(pasta):
    """O Gemini de verdade recusa a chave: se vier outro erro, o pedido do app não chegou nele."""
    tocar("Ajustes")
    tocar("Chave")
    adb("shell", "input", "text", "chave-de-teste-sem-valor")
    time.sleep(1)
    if teclado_aberto():
        adb("shell", "input", "keyevent", "4")
        time.sleep(1)
    tocar("Salvar")
    tocar("Diário")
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


def conferir_que_nao_fechou():
    log = adb("logcat", "-d", "-s", "AndroidRuntime:E").decode(errors="replace")
    if "FATAL EXCEPTION" in log:
        print(log[-6000:])
        raise SystemExit("o app fechou sozinho")


def main():
    apk, pasta = sys.argv[1], sys.argv[2]
    os.makedirs(pasta, exist_ok=True)
    # O celular do Rafael usa letra grande: é nela que as telas têm de caber.
    adb("shell", "settings", "put", "system", "font_scale", "1.3")
    adb("install", "-r", apk)
    adb("shell", "pm", "grant", PACOTE, "android.permission.POST_NOTIFICATIONS")
    adb("logcat", "-c")
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(8)
    foto(pasta, "01-diario")

    tocar("Ajustes")
    fotografar_rolando(pasta, "02-ajustes")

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

    adb("shell", "am", "force-stop", PACOTE)
    adb("shell", "am", "start", "-W", "-n", f"{PACOTE}/.MainActivity")
    time.sleep(5)
    pedir_ao_gemini_com_chave_falsa(pasta)

    conferir_que_nao_fechou()


if __name__ == "__main__":
    main()
