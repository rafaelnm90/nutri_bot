# CLAUDE.md

App Android pessoal do Rafael para contar calorias. Kotlin + Jetpack Compose,
um módulo só (`app/`), dados só no celular. Adapta as regras e as funções do
bot de nutrição dele (em Python). Mora na pasta `app_calorias/` do repositório
`rafaelnm90/nutri_bot`, ao lado do bot, mas é independente dele.

O `DECISOES.md` é o diário dos pedidos do Rafael: leia a área do que for mudar.

## Onde fica cada coisa (`app/src/main/java/com/rafaelnm90/calorias/`)

| Arquivo | O que tem |
|---|---|
| `Nutricao.kt` | Regras sem Android: `Alimento` e `Micros` (valores de 100 g), `Registro`, `Perfil`, `Fase`, `Calculos` (metas e faixas), `MetasNutrientes` (com a média de 7 dias, o `deOndeVem` e o `ondeTemBastante`, pela lista `PORCOES_DO_DIA_A_DIA`), `Acucar` (o açúcar do dia, que a TACO não traz), `Receita`, `corrigirAlimento` e `comCorrecoes` (o salvo corrigido vale nos recentes), `CheckIn`, a balança (`Balanca`, `semana`, `avisoDoPeso` e o que o perfil guarda ao salvar, `aoSalvarPerfil`), `Treino` (força e caminhada da semana), `Sugestao`, `Lembretes` (quando avisar e o texto), `Bebidas`, `Busca` e `Preparo` (peso cru ou em pó), `LeitorIa` (respostas do Gemini), `Taco` e `Jornada` (a jornada de hábitos: hábitos, escolhas, ordem e semanas das etapas, os mantidos e como cada hábito é achado no diário) |
| `Medidas.kt` | As medidas caseiras (sem Android): ler o `medidas.json`, com quanto a quantidade abre, o − e o + de meia em meia e o nome ("1½ colher de sopa") |
| `Banco.kt` | SQLite do celular: diário, meus alimentos, refeições salvas, água, jejum, exercícios, peso e a meta de cada dia. `versao` muda a cada gravação e as telas releem; `registrosEntre` lê um período |
| `Ajustes.kt` | Perfil (com fase e início dela) e chave do Gemini nas preferências do celular; a jornada de hábitos (`JornadaAjustes`) no arquivo de preferências à parte `jornada` |
| `Internet.kt` | `Gemini` (foto, descrição, correção, sugestão, rótulo, relatório e exercício, com cascata de modelos) e `OpenFoodFacts` (código de barras) |
| `Lembrete.kt` | Os lembretes: WorkManager a cada 30 min e as notificações |
| `Atualizacao.kt`, `Atualizador.kt`, `AtualizacaoTela.kt` | O app que se atualiza: a versão mais nova nas Releases (regras sem Android), o download conferido e o instalador do Android, e o quadro no Diário e nos Ajustes |
| `Copia.kt`, `CopiaCartao.kt` | A cópia de segurança: o formato e a conferência do arquivo (sem Android) e o quadro em Ajustes |
| `ReceitaTela.kt` | A tela Criar receita |
| `Componentes.kt` | Formato pt-BR, `Cartao`, `Opcao` (escolha única em quadro, para todas as listas de opção), diálogos de espera e aviso, `CampoNumero`, foto reduzida, `TacoNoApp` |
| `MainActivity.kt` | Tema e troca de abas (Diário, Peso, Ajustes) e das telas de adicionar e de montar a jornada |
| `DiarioTela.kt`, `AdicionarTela.kt`, `PesoTela.kt`, `AjustesTela.kt` | As telas |
| `NutrientesCartao.kt` | O cartão Nutrientes do Diário (o dia ou a média de 7 dias) e a janela de um nutriente: de onde veio e onde tem bastante |
| `JornadaTela.kt`, `JornadaCartao.kt` | A tela Montar a jornada e o cartão da jornada no Diário |

- `app/src/main/assets/taco.json`: a tabela TACO, gerada pelo workflow **App Calorias: TACO** (`ferramentas/gerar_taco.py`), que grava no branch `app-calorias-taco`; de lá ela entra por PR. Nunca escrever valores à mão.
- `app/src/main/assets/medidas.json`: as medidas caseiras dos alimentos da TACO, gerado por `ferramentas/gerar_medidas.py` com os gramas da Tabela de Medidas Referidas do IBGE (POF 2008-2009). O casamento dos nomes fica em `ferramentas/medidas_mapa.tsv`, uma linha por alimento; mudar ali e rodar o gerador (precisa do `xlrd` e de `ftp.ibge.gov.br` liberado). Os gramas nunca são escritos à mão. Alimento cru que se come cozido não tem medida.
- Chave fixa de assinatura: sem ela o APK novo não instala por cima e o Rafael perderia o diário. Nunca trocar depois da primeira instalação. Não fica no repositório (o `.gitignore` barra `*.jks`; o nutri_bot é público): está nos segredos do GitHub `ASSINATURA_JKS` (arquivo em base64) e `ASSINATURA_SENHA`, e na cópia de segurança do Drive dele. O workflow APK recria o `app/assinatura.jks` antes de montar.

## Testes e checagens

- A sessão na nuvem não baixa o Android SDK (a rede bloqueia `dl.google.com`). Quem compila é o GitHub Actions: o workflow **App Calorias: APK** roda os testes (`testReleaseUnitTest`) e monta o APK em todo PR que mexe em `app_calorias/`. Disparado à mão num branch que não é a main, ele só confere e fica verde mesmo sem os segredos: o passo "Montar o APK" pulado quer dizer que eles ainda faltam.
- Os workflows do app ficam na raiz do repositório (`.github/workflows/app_calorias_apk.yml` e `app_calorias_taco.yml`; o GitHub só lê os de lá) e só rodam quando `app_calorias/` muda. O `app_calorias_telas.yml` roda à mão e nos PRs que mexem nele, no `telas.py` ou nos arquivos `Atualiza*.kt`. No merge, só publica versão o que muda o APK (documentos, `ferramentas/` e testes não). O `deploy.yml` do bot ignora a pasta do app.
- O gerador da TACO tem o teste `ferramentas/teste_gerar_taco.py` (pandas e openpyxl), que o workflow TACO roda antes de gerar. Na sessão, a planilha só baixa com `www.nepa.unicamp.br` e `nepa.unicamp.br` liberados.
- Na sessão, `ferramentas/regras_local/testar.sh` compila as regras (`Nutricao.kt`, `Internet.kt`, `Copia.kt`, `Atualizacao.kt`, `Medidas.kt`) com o compilador Kotlin que vem no Gradle e roda todos os `*Teste` (na pasta `app/`, como o Gradle, para ler o `taco.json`). As telas ficam de fora. O org.json e o `android.util.Base64` de lá são imitações só para esses testes.
- Visual das telas: o workflow **App Calorias: Telas** liga um emulador, instala o app, guarda fotos de Ajustes, da montagem da jornada, da busca e do diário com comida lançada, confere que um pedido ao Gemini chega lá e que o app se atualiza para uma versão 1.2 servida no próprio teste (`ferramentas/telas.py`). A sessão na nuvem não baixa o artefato: as fotos vão pequenas no registro do job, em base64 depois de cada linha `===FOTO nome`. Em mudança de tela, rodar no branch (Run workflow) e olhar as fotos antes do merge.
- Regra de negócio nova fica em `Nutricao.kt` (sem Android) e ganha teste em `app/src/test`.
- Toda correção de bug ganha um teste que falha sem a correção.

## Como trabalhamos

- O app e os robôs da Shopee são projetos separados e independentes, sem ligação nenhuma. Nada do app passa pelo Telegram, pelos workflows (`avisar.yml` e outros) ou pelas rotinas dos robôs. Avisos e perguntas sobre o app ficam só na conversa do app.
- Responder em português simples.
- Antes de mudar como o app se comporta, perguntar pelo seletor de opções, com a recomendada primeiro. A opção fica aberta até o Rafael escolher. Se o seletor sumir sem resposta, mostrar a mesma pergunta de novo.
- Todo pedido do Rafael que define comportamento entra no `DECISOES.md`. Pedido novo que contradiz um antigo: riscar o antigo com "substituída em DD/MM/AAAA".
- Pedido concluído termina com um bloco "✅ Concluído": o que foi feito, o que muda no uso e onde achar no app.
- Nada ativa a conversa do app sozinho (sem rotina nem conferência agendada): o Rafael avisa quando quiser algo (25/12/2026).
- Um assunto por commit, em português, no formato `arquivo ou área: o que mudou`.
- PR, CI e merge: mudança pronta e validada → PR → workflow App Calorias: APK verde, montado com a chave fixa (rodou "Montar o APK", não "Montar o APK de teste") → merge. Sem os segredos `ASSINATURA_JKS` e `ASSINATURA_SENHA`, não fazer o merge: na main o workflow falha e não publica a versão. O merge publica a versão nova em Releases, de onde o Rafael baixa o APK no celular.
- Merge com "Create a merge commit", nunca squash nem rebase: o app entrou com `git subtree` e o histórico dele depende disso.
- Comentários em português explicam o porquê; sem histórico e sem emoji nos comentários.
- A chave do Gemini nunca entra no código nem no repositório: o Rafael digita no app.
