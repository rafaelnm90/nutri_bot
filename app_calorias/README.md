# Calorias

App Android pessoal de contagem de calorias, escrito do zero.

- **Diário**: calorias do dia dentro de uma faixa, proteína, carboidrato e
  gordura com faixa, micronutrientes, as quatro refeições, exercícios, água
  (35 ml/kg, mais o volume de álcool e refrigerante) e jejum; check-in semanal
  das fases; sugerir refeição, ler rótulo e relatório do dia pela IA; com a
  jornada de hábitos ligada, um cartão com a etapa da semana.
- **Adicionar alimento**: busca na tabela TACO (com medidas caseiras: unidade,
  colher, concha) e nos alimentos já usados, foto
  do prato (o Gemini reconhece e estima, e dá para corrigir conversando),
  código de barras (Open Food Facts) e descrição em texto.
- **Peso**: registro do peso, gráfico e meta.
- **Ajustes**: perfil e fase da dieta (calculam a meta), metas de água e jejum,
  lembretes, a chave do Gemini e a jornada de hábitos.
- **Jornada de hábitos** (opcional, ligada em Ajustes): um hábito por vez,
  começando pela bebida com açúcar, conferido pelo diário, com um toque para
  corrigir o dia.
- **Lembretes** (8h às 22h): água e comida atrasadas (o de água com o botão
  "+ 1 copo"), jejum cumprido, check-in e relatório.

As regras e as funções de IA vêm do bot de nutrição do Rafael. O app mora na
pasta `app_calorias/` do repositório do bot, mas é independente dele.

Os dados ficam só no celular (banco SQLite do app).

## Como o app se atualiza

Cada merge na `main` que muda o APK publica uma versão em **Releases**
(`calorias-v1.N`). Ao ser aberto, o app procura a versão nova (no máximo de 6 em
6 horas), baixa sozinho e mostra "Atualizar" no alto do Diário; o Android pede a
confirmação. Na primeira vez, pede também a permissão "instalar apps
desconhecidos" para o Calorias. Em Ajustes, "Procurar atualização" procura na
hora, e "Baixar pelo navegador" leva à página das versões (é por ela que se
instala a primeira vez: baixe `Calorias-1.N.apk` e toque nele). As versões novas
instalam por cima, sem perder o diário.

## Desenvolvimento

- Kotlin + Jetpack Compose, um só módulo (`app/`).
- `./gradlew testReleaseUnitTest` roda os testes de `app/src/test`.
- `./gradlew assembleRelease` monta o APK, assinado com a chave fixa (para as
  atualizações instalarem por cima). A chave e a senha ficam nos segredos do
  GitHub `ASSINATURA_JKS` (o arquivo em base64) e `ASSINATURA_SENHA`; o
  workflow APK recria o `app/assinatura.jks`. Para montar à mão, ponha o
  arquivo em `app/` e a senha na variável `ASSINATURA_SENHA`.
- O workflow **App Calorias: APK** testa e monta em todo PR que mexe no app e
  publica a versão no merge.
- O workflow **App Calorias: TACO** baixa a tabela oficial e grava o
  `taco.json` no branch `app-calorias-taco`.
- `python ferramentas/gerar_medidas.py` (precisa do `xlrd`) gera o
  `medidas.json` com a planilha do IBGE e o `ferramentas/medidas_mapa.tsv`.

Fontes dos dados: Tabela Brasileira de Composição de Alimentos (TACO, 4ª
edição, NEPA/UNICAMP), Tabela de Medidas Referidas para os Alimentos
Consumidos no Brasil (IBGE, POF 2008-2009) e Open Food Facts (licença ODbL).
