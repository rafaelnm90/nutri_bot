# DECISOES.md

Diário dos pedidos do Rafael sobre o app. Pedido novo que contradiz um antigo:
riscar o antigo com "substituída em DD/MM/AAAA" e registrar o novo abaixo.

## Origem e formato

- 11/10/2026: o Rafael quer um app como o Yazio (contador de calorias) só para ele. Escrito do zero, sem copiar código, imagens nem a base de alimentos do Yazio.
- 11/10/2026: formato: app Android de verdade (APK).
- ~~11/10/2026: código num repositório novo e privado, separado dos robôs da Shopee.~~ (substituída em 11/10/2026)
- ~~11/10/2026: o app vai, mais para frente, para o repositório `rafaelnm90/nutri_bot` (o do bot de nutrição dele). Até ele liberar, ninguém mexe no nutri_bot e o código espera fora do GitHub.~~ (substituída em 25/10/2026) O nutri_bot é público: a chave de assinatura e a senha não vão para o código; ficam nos segredos `ASSINATURA_JKS` e `ASSINATURA_SENHA` do GitHub (o Rafael cadastra ao levar o app) e na cópia do Drive.
- 25/10/2026: o Rafael liberou o nutri_bot ("Pode levar agora"). O app mora na pasta `app_calorias/`, com o histórico, e os workflows dele (App Calorias: APK e App Calorias: TACO) só rodam quando essa pasta muda. O código do bot não muda; o `deploy.yml` do bot ganhou um filtro para que mudança só no app não reinicie o bot no servidor. O filtro também ignora o próprio `deploy.yml` (assim o merge do app não reiniciou o bot); por isso ele ganhou o botão de rodar à mão (Actions → Deploy NutriBot → Run workflow), para quando só ele mudar.
- 11/10/2026: o APK novo é baixado do GitHub (Releases), não mandado pelo Telegram.
- 11/10/2026: até o código ir para o nutri_bot, uma cópia de segurança fica no Google Drive dele (pasta "App Calorias (cópia de segurança)"), um arquivo por arquivo do projeto.
- 25/10/2026: o app e os robôs da Shopee são projetos separados e independentes. Nada do app vai para o Telegram dos robôs (ele é só da Shopee). Avisos e conferências do app ficam na conversa do app~~, e uma rotina confere sozinha o que ficou pela metade~~ (a rotina: substituída em 25/12/2026) (pedido do Rafael: "sempre avisa aqui, e sempre tenta resolver automaticamente").
- 25/12/2026: a conversa do app não é ativada sozinha (o Rafael: "Tentar gastando crédito à toa meu. Só que é apenas para essa conversa. Quando eu quiser ativar alguma coisa do aplicativo, eu aviso aqui."). A rotina "Calorias: retomar trabalho pela metade" ficou desligada.
- 11/10/2026: o app adapta o que o nutri_bot já fazia (pedido do Rafael: "pegar alguns detalhes do original e adaptar"). Tudo o que ele marcou entrou; as seções abaixo dizem como.
- 25/12/2026: opção de escolha única em quadro separado, a marcada destacada (pedido do Rafael, com print das fases da dieta: "não ficou bem separado"). O nome em negrito e a explicação embaixo, menor.

## Funções essenciais (11/10/2026)

- Foto do prato pela IA.
- Código de barras.
- Água e jejum.
- Peso e objetivo.

## IA

- 11/10/2026: o app usa uma chave do Gemini nova, só dele, que o Rafael cola em Ajustes. Fica só no celular; se vazar, apaga-se só ela e os robôs não param.
- O que a IA estima (foto ou descrição) passa por uma revisão antes de entrar no diário: a pessoa desmarca itens e corrige os gramas.

## Padrões iniciais (escolhidos pelo Claude, a confirmar com o Rafael)

- Meta de calorias pela fórmula de Mifflin-St Jeor com o fator de atividade; ~~perder ou ganhar 0,5 kg por semana = 550 kcal a menos ou a mais por dia~~ (substituída em 11/10/2026 pelas fases); nunca abaixo de 1.500 kcal (homem) ou 1.200 kcal (mulher). Meta digitada à mão vale no lugar da calculada.
- ~~Macros: 50% carboidrato, 20% proteína, 30% gordura.~~ (substituída em 11/10/2026)
- ~~Água: 2.000 ml por dia~~ (substituída em 11/10/2026), copo de 250 ml. Jejum: 16 h. Tudo muda em Ajustes.

## Regras do nutri_bot (escolha de 11/10/2026: "do nutri_bot + Mifflin")

- Gasto do dia pela fórmula de Mifflin-St Jeor (o nutri_bot usa Harris-Benedict; o Rafael preferiu a Mifflin), vezes o fator de atividade (1,2 / 1,375 / 1,55 / 1,725, iguais aos do bot).
- Macros: 30% proteína, 40% carboidrato, 30% gordura, cada um com faixa (proteína ±15 g, carboidrato ±20 g, gordura ±10 g).
- ~~Calorias como faixa: meta ±100 kcal, nunca abaixo de 1.200 (meta à mão abaixo de 1.100: a faixa vira o próprio piso); ✅ dentro, ❌ fora, também no dia em curso, como no bot.~~ (substituída em 11/10/2026) O mínimo da meta continua 1.500 (homem) e 1.200 (mulher).
- 11/10/2026: calorias como faixa: meta ±100 kcal, nunca abaixo de 1.200. Quando o piso corta a faixa, ela fica com os 200 kcal de largura a partir dele (resposta do Rafael para meta à mão abaixo de 1.100: "1.200 a 1.400"; vale até a meta 1.300, onde as duas contas se encontram).
- 11/10/2026: o sinal das calorias no resumo: ✅ dentro da faixa, ❌ acima. Abaixo dela, ⏳ no dia de hoje (ainda dá tempo) e ❌ nos dias que já passaram (resposta do Rafael: "⏳ hoje, ❌ nos outros").
- 11/10/2026: na tela de adicionar comida, quando o dia não é hoje, o dia aparece embaixo do título ("Ontem", "Sex, 09/10"), para não lançar no dia errado sem perceber. A comida vai para o dia em que a pessoa tocou em ＋, mesmo que a meia-noite passe no meio.
- Água: 35 ml por kg (meta à mão opcional). Bebida alcoólica ou refrigerante (mesmo zero) soma o mesmo volume na meta do dia.
- 25/10/2026: prato com bebida no nome não soma na água quando a bebida vem depois de "ao", "na", "no" ("Frango ao vinho", "Costela na cerveja"). Depois de "com", a bebida conta como drink e soma ("Limonada com vodka", "Red Bull com vodka"), mesmo que raramente seja prato ("Strogonoff com conhaque"). Resposta do Rafael: "com" é drink.
- 25/10/2026: a refeição Lanches usa o plural nos textos: "Adicionar aos Lanches", "O que você comeu nos lanches?" (resposta do Rafael).
- Fases (no lugar do ritmo em kg por semana): Fase 1 Adaptação ±200 kcal, Fase 2 Ideal ±400 (a recomendada), Fase 3 Drástica ±600 (aviso: não usar por mais de 2 semanas). Quem está começando, Fase 1; quem tem experiência, Fase 2.
- Check-in semanal: 7 dias depois do começo da fase, o Diário pergunta fome e energia (muita fome/fraqueza, moderada/OK, sem fome/energia alta) e sugere recuar, manter ou avançar, com os textos do bot. A contagem recomeça quando ele responde ou muda a fase ou o objetivo.
- Micronutrientes com as metas do bot por idade e sexo: fibras mín. 25 g, açúcar máx. 50 g, sódio máx. 2.000 mg, cálcio, ferro, zinco, potássio, vitamina C e vitamina A (faixa até 3.000 mcg).

## IA (escolha de 11/10/2026: as quatro funções)

- Foto: os três cenários do bot (prato, tabela da embalagem lida ao pé da letra, não é comida), com o prato e os talheres como régua para os gramas.
- Corrigir item conversando, na revisão ("não foi pão de queijo, foi pão de leite"), e "esqueci um item".
- Sugerir refeição: 3 opções que cabem no que falta, com a fatia do horário do bot (café 25%, almoço 35%, lanche 15%, jantar 25%; depois das 19 h, com até 600 kcal faltando, fecha o dia).
- Ler rótulo no estilo Desrotulando (ingredientes ✅/❌, selo, marcas mais saudáveis, mercado em Minas Gerais).
- Relatório do dia pela IA, por botão no Diário.

## Acompanhamento (escolha de 11/10/2026: as quatro funções)

- Exercícios: o treino descrito em texto; a IA estima as calorias pelo peso da pessoa. ~~Aparecem como "Gastas" no resumo, sem mudar a meta.~~ (substituída em 25/12/2026) Entram em "Gastas" no resumo junto do basal, sem mudar a meta. Resposta do Rafael em 11/10/2026: "só mostrar" (não somar na meta, como no Yazio; a IA costuma superestimar o gasto).
- Lembretes no celular, das 8h às 22h, com as regras do bot: água atrasada 600 ml ou mais (de novo em 2,5 h se passa de 1 L, senão 4 h); comida atrasada mais de 35% do dia (de novo em 3 h se passa de 50%, senão 5 h). ~~Diferença do bot: nenhum lembrete de comida durante o jejum.~~ (substituída em 25/12/2026: ver "Melhorias") Também avisam o check-in semanal e, às 21 h, o relatório do dia.

## Jornada de hábitos (03/11/2026 a 05/11/2026)

- 03/11/2026: pedido do Rafael: "o usuário é questionado onde quer chegar, o que quer eliminar de hábitos e o que quer reduzir; você também pode tomar a frente do que deve ser eliminado, uma vez que existem hábitos que não podem ser mantidos de forma alguma."
- 03/11/2026: calorias como hoje (resposta do Rafael: "Contagem como hoje"): a jornada fica à parte, ligada em Ajustes. Calorias, fases da dieta, check-in e lembretes não mudam, com déficit desde o primeiro dia. Desligada, o app fica igual ao de antes da jornada.
- 03/11/2026: o app toma a frente, com cadeado, em três hábitos: bebida com açúcar, embutidos e álcool. Meta zero; um deslize não apaga nada; o que ele já não faz começa como mantido; o resto ele escolhe (eliminar, reduzir com teto ou não é meu caso).
- 03/11/2026: a etapa vence com 2 semanas boas seguidas. Semana boa: 5 de 7 dias na meta nos hábitos de todo dia (nos de eliminar, 1 deslize perdoado) e dentro do teto nos de vezes por semana. Um dia ruim não zera nada. O vencido segue conferido como mantido.
- 03/11/2026: cada parte da jornada é uma etapa (resposta do Rafael: "Etapa", como em "Jornada de hábitos: Etapa 2 de 8, Água"). As fases da dieta continuam Fase 1 Adaptação, 2 Ideal e 3 Drástica.
- 04/11/2026: a jornada aparece num cartão curto no topo do Diário, antes do Resumo, com a etapa atual, os toques do dia e os mantidos numa linha.
- 04/11/2026: a jornada vale para todos os objetivos (Emagrecer, Manter e Ganhar).
- 04/11/2026: depois da vitória, a próxima etapa espera o toque em "Começar a próxima".
- ~~04/11/2026: dia sem nada lançado fica sem dado (não conta a favor nem contra). A semana só pode ser boa com pelo menos 5 dias lançados, e a sequência de semanas só espera.~~ (substituída em 04/11/2026)
- 04/11/2026: dia sem nada lançado fica sem dado (não conta a favor nem contra). A semana só pode ser boa com pelo menos 5 dias lançados; com menos, a sequência de semanas só espera. A exceção é a semana com 2 dias ou mais com deslize: ela conta como ruim e zera as semanas boas seguidas, mesmo com menos de 5 dias lançados (resposta do Rafael: "Conta como ruim"; 2 deslizes já passam do perdão).
- ~~04/11/2026: saúde: uma pergunta só, ao ligar a jornada (rins, coração, fígado, insulina, gravidez, transtorno alimentar). Um sim deixa só o que é seguro: sem etapas de água e proteína, sem eliminar com cadeado (vira reduzir), sem contar semanas seguidas (passa de etapa quando quiser) e com "siga o seu médico". A resposta fica só no celular.~~ (substituída em 04/11/2026)
- 04/11/2026: saúde: uma pergunta só, ao ligar a jornada: rins, coração, fígado, insulina ou remédio para diabetes que pode baixar demais o açúcar (como glibenclamida ou gliclazida, que também podem dar hipoglicemia, como a insulina, embora com risco menor; ADA, 2025), gravidez ou amamentação, transtorno alimentar (resposta do Rafael: "Incluir os dois"). Um sim deixa só o que é seguro: sem etapas de água e proteína, sem cadeado, sem contar semanas seguidas (passa de etapa quando quiser) e com "siga o seu médico". Sem cadeado, a bebida com açúcar e os embutidos começam em reduzir, com teto, e o álcool começa em eliminar, o mais seguro para quem respondeu sim: na gravidez e em doença do fígado o indicado é álcool zero, e com insulina ou remédio que pode baixar demais o açúcar ele pode dar hipoglicemia horas depois (ADA, 2025); dá para trocar (resposta do Rafael: "Começa em eliminar"). O teto da bebida com açúcar no modo seguro é 1 copo de 200 ml por dia (uns 20 g de açúcar; OMS, 2015), e o dia só é deslize acima dele (resposta do Rafael: "1 copo de 200 ml/dia"). A resposta fica só no celular.
- 04/11/2026: jejum: a meta continua aceitando até 72 h, mas avisa acima de 24 h ("só com acompanhamento médico"), com a jornada ligada ou não.
- 04/11/2026: café e chá adoçados em casa ficam no reduzir, com teto: até 1 colher de chá rasa por xícara (uns 4 g), ou nada.
- 04/11/2026: suco 100% de fruta fica no reduzir: até 150 ml por dia, junto com a refeição.
- 04/11/2026: trocas da etapa da bebida: primeiro água, água com gás e chá sem açúcar; refri zero só como ponte. A regra da água fica igual.
- 04/11/2026: o Sugerir refeição pede à IA que evite o que foi eliminado (bebida com açúcar, embutidos, álcool).
- 04/11/2026: o cigarro entra na lista do eliminar, conferido por toque, com "não é meu caso", a indicação do tratamento de graça pelo SUS (INCA) e o aviso de que parar costuma trazer uns 4 a 5 kg no primeiro ano (Aubin e outros, BMJ, 2012).
- ~~04/11/2026: onde quer chegar: mostra a primeira parada, de 5% a 10% do peso de hoje, quando o peso meta está longe (AHA/ACC/TOS, 2013), e um aviso leve, sem travar, se o peso meta der IMC abaixo de 18,5 (ou de 22 a partir dos 60 anos).~~ (substituída em 04/11/2026)
- 04/11/2026: onde quer chegar: mostra a primeira parada, de 5% a 10% do peso de hoje, quando o peso meta está longe (AHA/ACC/TOS, 2013), e um aviso leve, sem travar, se o peso meta der IMC abaixo de 18,5 (ou de 22 a partir dos 60 anos). Com o sim na saúde, no lugar da primeira parada aparece "Com a sua resposta de saúde, combine a meta de peso com o seu médico." (resposta do Rafael: "Combinar com o médico"; na gravidez não é hora de dieta para emagrecer).
- 04/11/2026: bebida adoçada feita em casa, fora o café e o chá (suco ou limonada com açúcar, leite com achocolatado), conta como bebida com açúcar (resposta do Rafael: "Conta"; a dose é de refri).
- 04/11/2026: a semana que acabou de fechar também aceita correção: tocar na linha "Semana passada" abre os 7 dias dela (na segunda-feira, dá para acertar o domingo).
- 04/11/2026: na montagem, a lista do reduzir começa toda em "Não é meu caso", e ele marca só o que quer reduzir.
- 04/11/2026: montar de novo com a mesma etapa em curso guarda o início, os dias e os toques; só mudar a resposta de saúde recomeça a etapa (resposta do Rafael: "Guarda a etapa"; mudar um item do reduzir não apaga os dias da etapa). A etapa já vencida não volta a contar e segue esperando "Começar a próxima", com qualquer resposta de saúde, pelas regras da vitória acima.
- 04/11/2026: a pergunta de saúde e a do cigarro ficam na tela Montar a jornada, e o botão "Começar a jornada" espera as duas respostas (resposta do Rafael: "Espera as duas").
- 04/11/2026: gordura trans: uma linha de aviso no fim da lista do eliminar, sem botões e sem etapa (resposta do Rafael: "Uma linha de aviso"): o óleo parcialmente hidrogenado, a principal fonte dela, é proibido nos alimentos no Brasil desde 2023 (ANVISA, RDC 632/2022, que substituiu a RDC 332/2019).
- 04/11/2026: o sal (sódio) fica fora da lista do reduzir (resposta do Rafael: "Fica fora"): o teto de 2.000 mg de sódio por dia já está no cartão Nutrientes do Diário.
- 04/11/2026: a jornada chega em passos. O passo 1 traz o interruptor em Ajustes, a tela Montar a jornada, o cartão no Diário, a etapa da bebida com açúcar, o aviso do jejum e o Sugerir refeição sem o que foi eliminado. As outras etapas, a conferência dos mantidos, a pausa, o mapa da jornada e os lembretes novos vêm nos próximos.
- 05/11/2026: bebida pronta conta como bebida com açúcar a partir de 2,5 g de açúcar por 100 ml ou, sem o açúcar informado, de 5 g de carboidrato por 100 ml (resposta do Rafael: "2,5 g por 100 ml"; abaixo disso é "baixo teor de açúcar" no Regulamento CE 1924/2006). O app acha a bebida pelo diário: pelo nome (uma lista da jornada, além das bebidas que o app já reconhece) ou pela marca "pede água". Ficam de fora o álcool e a cerveja sem álcool (a troca sugerida para ele), o zero, diet e light ("zero lactose" e "zero gordura" não contam como zero), a água, a água de coco, o café, o chá feito em casa, o leite puro e o suco 100%. Um toque no dia vale mais que a conta.
- 05/11/2026: "Outro hábito" nunca aceita como eliminar uma refeição, um grupo inteiro (arroz, feijão, pão, fruta, leite, óleo), o sal ou a água, nem escritos de outro jeito ("cortar o pão", "arroz e feijão", "ficar sem jantar"), e explica o porquê; reduzir sempre pode (resposta do Rafael: "Barra e explica").
- 05/11/2026: o cartão da jornada só aparece no dia de hoje do Diário (resposta do Rafael: "Só hoje").
- 05/11/2026: a tela Montar a jornada abre pelo botão "Montar a jornada" em Ajustes, com a jornada ligada, e, enquanto a jornada não foi montada, pelo cartão do Diário; montar de novo é por Ajustes (resposta do Rafael: "Ajustes e cartão").
- 05/11/2026: a linha da gordura trans fica no fim do cartão "O que sai da rotina", depois do álcool e antes do cartão do cigarro (resposta do Rafael: "Depois do álcool").
- 05/11/2026: "Onde quer chegar" usa o peso, o peso meta e o objetivo do perfil, sem campos novos: o que mudar ali muda o perfil, e a meta de calorias calculada acompanha (resposta do Rafael: "Os do perfil"). A primeira parada aparece com o peso meta mais de 10% abaixo do peso de hoje (resposta do Rafael: "Meta mais de 10% abaixo").
- 05/11/2026: o Sugerir refeição evita tudo o que saiu da rotina: o que está em Eliminar ou em "Já não faço", nos obrigatórios, na lista do reduzir e em "Outro hábito" (resposta do Rafael: "Tudo o que saiu").

## Melhorias (25/12/2026)

O Rafael perguntou o que eu melhoraria e consertaria no app e no conceito de emagrecimento. Respondi com 16 pontos e ele pediu: "Pode começar pelo q vc quiser e inserir todos esses pontos". Os detalhes abaixo foram escolhidos pelo Claude, a confirmar com o Rafael.

### Contagem e sinais (pontos 1, 2, 8 e 10)

- Busca: primeiro quem começa pela palavra digitada, com a palavra inteira antes do começo dela ("maçã" antes de "macarrão"); o pronto antes do cru que se come cozido e do pó; depois o que já foi usado, os mais comuns do prato, os preparados e o nome mais curto. Palavras de ligação não contam ("pão de forma"), e há sinônimos e apelidos do dia a dia que a TACO não escreve (mussarela, macaxeira, aipim, bolacha, peixe, arroz branco, café preto, bife, filé de frango, coca, castanha do pará, strogonoff, kibe...). "Café sem açúcar" acha o café.
- Na TACO, o cru de cereal, leguminosa, carne e peixe aparece com "Peso cru, antes de cozinhar", e o pó com "Peso do pó, antes de misturar": na busca, na quantidade e no diário (vale para o que já foi lançado).
- A busca avisa que o leite de vaca da TACO é em pó e que o macarrão é só cru.
- Atalho "Óleo, azeite ou manteiga do preparo" na tela de adicionar, começando em 10 g (número escolhido pelo app, sem fonte oficial). A IA passa a listar o óleo, o molho e o açúcar do preparo como itens à parte, na foto e na descrição (na correção de um item, não, para não contar duas vezes).
- Proteína é um mínimo: abaixo, ⏳ hoje e ❌ nos outros dias; acima, ✅. Com o sim na pergunta de saúde da jornada (que inclui doença nos rins), o teto da faixa continua.
- Açúcar: a TACO não traz. Conta o açúcar livre, como na recomendação da OMS: o das frutas inteiras, das verduras e do leite não entra. O carboidrato do açúcar, mel, melado, rapadura, suco, caldo de cana, isotônico e refrigerante dela conta como açúcar; os doces e adoçados (paçoca, curau, bebida láctea...) aparecem como ❔, com o nome. Nos alimentos criados à mão e do código de barras sem o açúcar, o doce e a bebida adoçada também ficam ❔. Nada muda no que a IA estimou.
- ~~A frase embaixo da faixa passa a ser "A faixa é o alvo do dia. O que muda o peso é a média das semanas: um dia fora não estraga nada." (a de antes falava como se um dia já mudasse o peso).~~ (substituída em 26/12/2026: ver "Telas menos confusas")

### Jejum, lembretes e relatório

- Jejum aberto há mais de 4 h além da meta é tratado como esquecido: o cartão oferece "Comi às…", que pede o dia e a hora em que voltou a comer (o "Mudar início" continua), e os lembretes de comida voltam.
- Lembrete de comida sem nada lançado no dia pede para registrar, em vez de dizer que você comeu pouco.
- O relatório do dia manda para a IA a faixa de calorias, a proteína mínima (no modo seguro, com o teto) e o aviso de não descontar o exercício de novo.

### Tabela TACO

- A planilha oficial traz a feijoada com o nome "L" na aba principal, e ela não aparecia na busca. O gerador passou a usar o nome de outra aba quando o principal vem quebrado.
- Vitamina A: a planilha traz o valor em equivalente de retinol (RAE) só em parte dos alimentos; o gerador agora usa o RE ou o retinol quando o RAE vem vazio. 56 alimentos (ovo, manteiga, queijos, leite, iogurte...) saíam com zero.

### Balança, semana e exercícios (pontos 4 a 7 e 9)

- Peso pela média de 7 dias: a aba Peso mostra o último peso, a média e a meta, e quanto falta pela média. Dá para registrar o peso de um dia passado; só o mais novo muda o do perfil (e a meta de calorias). Apagar pede confirmação. O gráfico põe cada pesagem na sua data, com a linha da média.
- "Sua semana" (aba Peso): os 7 dias até ontem. Conta o dia anotado com 3 refeições ou mais, ou com pelo menos 60% da meta. Mostra os dias na faixa (cada dia com a meta que valeu nele, que o app passa a guardar), a média de calorias e de proteína e a variação do peso pela média.
- A balança confere a meta (cartão no Diário) quando há diário em 15 dos últimos 21 dias e 2 pesagens na 1ª e na 3ª semana. Peso quase parado (menos de 0,2 kg) ou indo para o outro lado (com aviso próprio, "o peso subiu" ou "caiu") comendo na faixa: sugere 100 kcal a menos (a mais, ganhando massa); comendo fora da faixa, acima ou abaixo, só avisa. Perdendo mais de 1% do peso por semana (ganhando mais de 0,5%): sugere o contrário. Depois de chegar ao peso meta, não sugere apertar. Nada muda sem o toque. Depois da resposta, ou de trocar a fase ou o objetivo, espera 3 semanas. O botão diz quanto a meta muda de verdade: perto do mínimo seguro (1.500/1.200) muda menos, e abaixo de 50 kcal de diferença ele não aparece. O ajuste aparece em Ajustes, com o botão de tirar, e zera ao trocar o objetivo. Emagrecendo na Fase 3 não aperta mais.
- Fase 3 por 2 semanas ou mais: aviso com "Voltar para a Fase 2" ou "Continuar por enquanto" (volta em 3 dias). Com o check-in semanal na tela, é ele que manda voltar, sem o segundo aviso. Com o peso mudando rápido demais, o check-in não oferece avançar de fase.
- Meta atingida (pela média de 7 dias, tendo começado do outro lado dela): oferece "Passar para Manter o peso" ou "Ainda não" (volta em 14 dias). A aba Peso só diz "Meta atingida" com essa mesma regra; meta do lado errado do objetivo pede para conferir Ajustes. A comparação usa uma casa decimal. Em Manter, avisa quando a média passa 2 kg ou mais do peso meta ("Peso acima da meta").
- Um dia passado no Diário é julgado pela meta que valeu nele, como na "Sua semana". A proteína da semana mostra o teto no modo seguro.
- Meta de calorias à mão abaixo do mínimo seguro: aviso em Ajustes.
- Força e caminhada: a meta da OMS (2 dias de força e 150 minutos de aeróbico por semana, o puxado em dobro), contada pelas descrições dos exercícios dos últimos 7 dias; aparece no cartão de exercícios e em "Sua semana". Remada, rosca, leg press e prancha contam como força; "corda" só como aeróbico quando é pular corda (tríceps na corda é musculação).

### Uso do dia a dia (pontos 11 a 15)

- ~~Botão "+ Comida" fixo embaixo no Diário~~ (substituída em 26/12/2026: barra "Adicionar ao Almoço" acima das abas) abre a tela de adicionar na refeição da hora (café das 5h às 10h59, almoço das 11h às 14h59, jantar das 18h às 22h59, lanche no resto). O nome no alto da tela troca a refeição. Na volta, o Diário fica onde estava.
- Refeição vazia com a do dia anterior anotada: "Repetir de ontem" (vendo um dia passado, "Repetir do dia anterior") lança os mesmos itens com um toque.
- "⭐ Salvar refeição" guarda os itens da refeição com um nome; as salvas aparecem na tela de adicionar e entram com um toque. Salvar com um nome que já existe troca; apagar uma salva não mexe no diário.
- "+ Criar receita": nome, ingredientes com a quantidade, peso pronto (opcional; sem ele vale a soma) e porções. A receita vira um alimento de "Meus alimentos", com a porção; se algum ingrediente não tem o açúcar sabido, a receita mostra ❔.
- Corrigir um alimento salvo: o lápis em "Meus alimentos", ou "✏️ Corrigir os valores" no produto lido pelo código de barras. Dá para apagar. Os recentes passam a usar os valores corrigidos (e os da TACO de agora); o que já está no diário não muda.
- Aviso quando as calorias não batem com os carboidratos, as proteínas e as gorduras (bebidas ficam de fora).
- Criar alimento aceita o açúcar (opcional; 0 digitado vale zero, vazio é "não sei").
- Um toque fora não apaga o que foi digitado nem a análise da IA (a análise também não fecha com o voltar). Girar o celular não recria a tela.
- Cópia de segurança em Ajustes: "Salvar cópia" grava um arquivo com o diário, o peso, os alimentos, as refeições salvas, os ajustes e a jornada, sem a chave do Gemini; "Restaurar uma cópia" troca o que está no app pela cópia, depois de confirmar.

### Consertos da análise do app (25/12/2026)

Pedido dele: "Vc tem liberdade de melhorar e corrigir o app analisando ele". Escolhas do Claude, a confirmar.

- A quantidade abre já no teclado, com o número selecionado (também as gramas na lista da IA, ao tocar).
- Editar um item do diário: "Cancelar" e "Salvar" embaixo, "Apagar do diário" dentro do quadro, e dá para mudar a refeição. No exercício, "Cancelar" e "Apagar".
- "Encerrar jejum" antes da meta pede confirmação.
- Horários aceitam "2030", sem os dois pontos.
- Nomes compridos aparecem em duas linhas.
- ~~A água de hoje aparece também no resumo, com o botão do copo.~~ (substituída em 26/12/2026: a água fica só no resumo)
- No quadro de nutrientes, o mínimo ainda não alcançado hoje aparece com ⏳, não como erro.
- A espera da IA e da internet tem "Cancelar" (o voltar também cancela). Quando falha, o aviso oferece "Tentar de novo" com a mesma foto ou o mesmo texto; a descrição digitada fica guardada até virar itens.
- Na busca, "✨ Calcular com a IA" o que foi digitado, e "+ Criar alimento" já vem com o nome. "miojo" e "torresmo" também acham na tabela TACO.
- Depois de lançar um item, a busca se limpa e o rodapé mostra o último, com "Desfazer".
- Código de barras: o leitor aproxima sozinho e aceita o número digitado; etiqueta de balança do mercado (13 dígitos começando com 2) pede a busca pelo nome; produto sem calorias no Open Food Facts já vem com o nome no formulário.
- Ajustes não salva valor que não faz sentido: altura de 100 a 250 cm, peso de 20 a 400 kg, ano de nascimento com 4 dígitos, calorias de 500 a 10.000, água de 500 a 10.000 ml, copo de 50 a 2.000 ml e jejum de 1 a 72 h. O erro aparece embaixo do campo e o Salvar diz quais são. Na jornada, só o peso impossível trava o botão.
- O botão Salvar fica fixo embaixo de Ajustes quando há mudança não salva. Os campos não se perdem se o Android fechar o app no meio (ida ao navegador buscar a chave).
- Lembretes ligados com os avisos bloqueados no celular: o quadro avisa e leva às configurações do app.
- A chave do Gemini fica fora do backup do Google, como em "fica só neste celular"; na troca de celular por cabo ela vai junto. Num celular novo restaurado pela nuvem, é colar a chave de novo.
- Tocar num lembrete traz o app como estava, sem fechar a tela aberta.
- O fim de Ajustes mostra a versão do app.
- Açúcar: no código de barras e no alimento criado à mão, o açúcar do leite, do queijo, do iogurte natural e da fruta não conta (não é açúcar livre), mesmo com o rótulo trazendo. Na IA, o pedido agora é só o açúcar livre.
- Sódio: a TACO mede a comida cozida, grelhada, assada, refogada ou frita sem o sal. Com item assim no dia, o sódio aparece como "pelo menos isso" (❔). O atalho do preparo ganhou "Sal" (1 g), e a IA conta o sal do preparo.
- "Criar alimento" e "Corrigir alimento" aceitam fibra e sódio (opcionais).
- A sugestão de refeição recebe quanto falta de proteína e de fibra (no modo seguro, o teto de proteína). O relatório antes das 20h é um balanço parcial.
- "Desde DD/MM" no peso compara médias de 7 dias e só aparece com 14 dias entre a primeira e a última pesagem.
- Meta que parou no mínimo seguro diz isso em Ajustes.
- Gemini: a lista de modelos passou a ser 3.8 Flash, 3.6 Flash, 3.5 Flash-Lite, 3 Flash (prévia) e, de reserva, Helium e Hydrogen (os antigos saíram de linha). Depois de uma demora, o Flash-Lite vem antes. Sem "temperature" no pedido.
- Chave recusada (401) para na hora e manda conferir em Ajustes. Cota do dia esgotada diz que volta de madrugada, sem prometer segundos.
- A foto vai para a IA já girada pela orientação que a câmera gravou.
- Alimento corrigido: as refeições salvas e o "Repetir de ontem" também usam os valores novos, na mesma quantidade (com dois alimentos de mesmo nome, fica o que foi lançado). Uma correção que troca o nome alcança o que já tinha sido lançado, sem aparecer duas vezes nos recentes.
- "Corrigir os valores" de um produto lido parte do alimento salvo, com a porção do rótulo. O açúcar de uma receita incompleta não vem preenchido (é só uma parte). Apagar um alimento salvo pede confirmação.
- Jornada: receita que leva açúcar, mel, leite condensado, achocolatado ou outra bebida com açúcar conta como bebida com açúcar, mesmo sendo suco, vitamina ou leite batido; numa receita sem o açúcar completo, o carboidrato ainda diz se conta.
- Um toque fora não fecha a quantidade, a edição de um item nem a hora do jejum. Toque duplo numa refeição salva lança uma vez só. A receita sendo montada volta se o Android fechar o app.
- Restaurar uma cópia sem alguma parte (um arquivo editado ou cortado) é recusado, sem mudar nada.
- Açúcar: a fruta só conta como natural quando o nome fica na própria fruta (variedade, corte, fresca ou seca). Com marca, "caseira" ou "do amor", vale o rótulo. No leite, no iogurte natural e no queijo, um rótulo acima de 10 g em 100 g é açúcar posto (o leite em pó não). "Leite Moça", Nescau e Toddy contam como doce.
- Sódio nas receitas: só pede o sal a receita com comida que se cozinha e sem sal entre os ingredientes (vitamina e salada de frutas não pedem). Com sal já lançado no dia, o aviso deixa de pedir para lançar de novo.
- Receita: leite condensado "zero lactose" ou "light", achocolatado light e outros adoçantes continuam contando como açúcar; zero, diet e sem açúcar tiram.
- Um nome antigo que já serviu a dois alimentos salvos não troca nada ao repetir: fica o que foi lançado.
- Com um modelo do Gemini sem cota do dia e os outros fora do ar ou demorando, a mensagem manda tentar daqui a pouco, sem dizer que só volta de madrugada.
- No aviso com "Tentar de novo", um toque fora não fecha (a foto ou o texto continuam guardados).

### Jornada: as próximas etapas (ponto 16, 25/12/2026)

Pedido dele: "Na jornada, as próximas etapas, sem deixar de conferir o refrigerante." Escolhas do Claude, a confirmar.

- Ordem das etapas: bebida com açúcar, embutidos, álcool, cigarro, água, proteína e os hábitos do reduzir, na ordem da lista. A próxima começa no "Começar a próxima", e o cartão mostra "Etapa N de M".
- Água e proteína: fora do modo seguro, entram como "Incluir" ("Não é meu caso" tira). Vale bater a meta em pelo menos 5 dias da semana: a de água do app e o mínimo de proteína do Resumo. Hoje abaixo da meta ainda não conta.
- Reduzir, com os tetos que a montagem já mostrava: bebida com açúcar até 1 copo de 200 ml por dia; café ou chá adoçado, 1 colher rasa por xícara; suco até 150 ml por dia; cafeína até 400 mg por dia (200 mg com o sim na saúde, que junta a gravidez e a amamentação); embutidos e fritura, 1 dia na semana; ultraprocessados, delivery, beliscar e comer depois do jantar, 2 dias; doces e refri zero, 3 dias; álcool, 2 doses; carne vermelha, 500 g. Eliminar: 1 deslize na semana é perdoado.
- O app acha cada hábito pelo nome do que foi lançado; um toque no dia vale mais que a conta. Cigarro, beliscar e comer depois do jantar o diário não vê: são dois botões no cartão.
- Os mantidos ("Já não faço" e os vencidos) seguem numa linha no cartão, conferidos nos últimos 7 dias; o toque abre os dias de cada um, para corrigir. A bebida com açúcar entra na linha também quando espera a vez. No modo seguro, a água e a proteína vencidas saem da linha e voltam se a resposta mudar.
- A vitória vem um dia depois do fim da 2ª semana boa, para ainda dar para corrigir o último dia; nesse dia o cartão avisa.
- O açúcar, o mel, o melado ou a rapadura lançado à parte conta na bebida da mesma refeição: no café ou chá sem açúcar (o mel sem a bebida no nome, só no chá, porque no café da manhã costuma ser do pão); sem café nem chá, no suco ou limonada, que vira bebida com açúcar e deixa de ser suco 100%. No teto, são até 5 g por xícara e, na bebida, os ml do suco.
- Em item vindo da IA, açúcar 0 é sem açúcar (antes, o carboidrato do leite marcava o cappuccino como adoçado).
- Vencido em "Reduzir" e depois marcado "Não é meu caso", o hábito continua conferido pela regra com que foi vencido.
- A meta de água de cada dia passado é a anotada nele, como a de calorias (ou a do peso que valia na data): uma pesagem nova não muda semanas que já fecharam.
- Hoje abaixo da meta de água ou de proteína aparece com ⏳, e não com o laranja de deslize.
- A recusa ("Não é meu caso") da água e da proteína continua valendo depois de passar pelo modo seguro.
- O app passou a achar: cerveja "zero" e "0,0" como sem álcool; cachorro-quente, misto quente e salsichinha como embutido; chá gelado, mate Leão, guaraná natural e milk shake como bebida com açúcar; quibe, churrasco, X-tudo e Big Mac como carne vermelha (sanduíche conta 1/3); arroz doce, maria mole e fruta em calda como doce, sem pegar batata e milho doce; caipirinha e outros drinks como 1 copo. "Frango pinga e frita" e "rosquinha de pinga" não contam como bebida, e quibe de abóbora, berinjela ou quinoa não conta como carne.
- "Outro hábito" fica anotado, mas ainda não vira etapa. A pausa, o mapa da jornada e os lembretes novos ainda não foram feitos.

### Segunda rodada de consertos (25/12/2026)

Com a mesma liberdade para melhorar e corrigir. Escolhas do Claude, a confirmar.

- O relatório antes das 20h pede o que falta de calorias, proteína e água e um conselho para o resto do dia, sem julgar o déficit nem falar de amanhã.
- O aviso de água tem o botão "+ 1 copo": anota o copo sem abrir o app e tira o aviso.
- Jejum: com os lembretes ligados, das 8h às 22h, um aviso quando a meta é atingida, uma vez por jejum; no esquecido, não.
- A resposta da IA (sugestão, rótulo, relatório) só fecha no "Fechar" ou no voltar. Sair da montagem da jornada ou da aba Ajustes com algo não salvo pergunta "Sair sem salvar?"; em Ajustes, a meta diz "(depois de salvar)" quando o que está nos campos a muda.
- A marca escrita na frente do nome do produto ("Italac Leite Integral") vai para o fim quando o resto é leite, iogurte, queijo ou creme de leite: o açúcar natural deles continua sem contar. "Danone" no nome não faz o iogurte natural virar doce.
- A sugestão de refeição recebe também a gordura e o carboidrato do dia contra a meta.
- No modo seguro, o cartão do jejum manda fazer jejum só com orientação médica, sem bloquear. Os lembretes não mudam.
- Produto do código de barras sem calorias: o quadro se chama "Produto sem calorias".
- ~~Em Ajustes, embaixo da versão, "Baixar a versão mais nova" abre a página de versões no GitHub.~~ (substituída em 25/12/2026) O app se atualiza por dentro (abaixo); o link fica como "Baixar pelo navegador".
- Sódio: o alimento feito à mão ou lido pelo código de barras sem o sódio aparece como "pelo menos isso", com o nome; o 0 digitado ou do rótulo vale zero. A receita com um ingrediente assim (ou sem o sal do preparo) avisa "falta sal ou sódio na receita".
- Número digitado como "0.500" vale meio: o ponto só separa milhar depois de um número de 1 a 9.

### Resumo: um número só e o basal (25/12/2026)

Pedido do Rafael, com um print (a bola "294 Acima" e a frase "passou 194 kcal do teto"): "Um fala q eu passei 294 o outro fala q eu passei 194, padronize isso e outra os gastos calóricos coloque o gasto basal não foi zero msm".

- ~~A bola e a frase comparam com a meta (a bola diz "Acima da meta" quando passa); a faixa decide só o ✅ ou ❌ e a cor. Escolha do Claude, a confirmar (a outra era comparar com o teto).~~ (substituída em 26/12/2026) A bola compara com a meta (diz "Acima da meta" quando passa) e a frase não repete o número; a faixa decide o ✅ ou ❌ e a cor. Escolha do Claude, a confirmar (a outra era comparar com o teto).
- "Gastas" soma o metabolismo basal (Mifflin-St Jeor) e o exercício: hoje, o basal até a hora; num dia passado, o do dia inteiro, pelo peso que valia nele. Uma linha embaixo mostra as duas partes. A meta não muda. Escolha do Claude, a confirmar.

### O app se atualiza pelo próprio app (25/12/2026)

Pedido do Rafael: "Add no aplicativo uma forma de atualizar sozinho pelo próprio app". Escolhas do Claude, a confirmar.

- Ao ser aberto (no máximo de 6 em 6 horas), o app procura a versão nova nas Releases do GitHub e a baixa sozinho; no alto do Diário aparece "Atualizar" ("Depois" esconde até o dia seguinte). Em Ajustes, "Procurar atualização" procura na hora.
- O Android pede a confirmação a cada versão e, na primeira vez, a permissão "instalar apps desconhecidos" para o Calorias. Sem instalação escondida: no Xiaomi ela costuma ser barrada.
- Risco: o Play Protect pode reclamar de um app de fora da loja que instala apps. Se barrar, o plano é tirar a permissão e voltar a baixar pelo navegador. Antes de instalar a primeira versão com isso, Ajustes > Salvar cópia.
- O APK baixado é conferido pelo tamanho e pelo SHA-256 que o GitHub informa; o Android só instala com a mesma assinatura e número maior.
- Só publica versão o que muda o APK: mudança só de documento, ferramenta ou teste não pede atualização.

### Medidas caseiras (ponto 3, 25/12/2026)

Do ponto 3 da lista ("Não há medida caseira... um pão francês vira 300 kcal, em vez de uns 150"). Escolhas do Claude, a confirmar.

- Os gramas de cada medida vêm só da Tabela de Medidas Referidas para os Alimentos Consumidos no Brasil (IBGE, POF 2008-2009), nunca escritos à mão. 365 dos 593 alimentos da TACO têm medida; o casamento está em `ferramentas/medidas_mapa.tsv`.
- Até 4 medidas por alimento, embaixo da quantidade ao adicionar (também o ingrediente da receita) e ao editar no Diário, com − e + de meia em meia. Digitar o número vale por cima.
- Abrem em 1 unidade ou fatia, e não em 100 g: pão francês e de forma, ovo, bolo pronto, acarajé, a maioria das frutas inteiras ou em fatia (banana, laranja, maçã, mamão, melancia) e o leite fermentado. Os outros continuam em 100 g, e o alimento já usado abre na última quantidade.
- Coxinha, quibe e empada não abrem em 1 unidade: a do IBGE tem 50 a 55 g, e a de lanchonete costuma pesar mais.
- Alimento cru que se come cozido (arroz, feijão, carne) não tem medida. Na dúvida, a medida ficou de fora (o shoyu, por exemplo: 6 g por colher no IBGE, quando uma colher pesa quase o triplo).
- Ponto fraco da tabela: 8 g por colher de sopa de óleo ou azeite (uma colher bem cheia passa disso) e 32 g de manteiga ou margarina (colher cheia).


### A foto e a balança (26/12/2026)

Pedido do Rafael: "A ia deveria observar qndo eu colocar uma foto, deveria levar em consideração tudo da foto, até mesmo balança caso o prato. Na foto tiver sobre a balança". Escolhas do Claude, a confirmar.

- A IA olha a foto inteira (comida, recipiente, talheres, copos, embalagens, rótulos e, sobretudo, o visor de uma balança) e diz numa frase o que usou.
- Com o visor legível, o peso vale mais que a estimativa pelo olho: o app divide o peso da comida entre os itens que estão na balança, na proporção das estimativas. O que está fora da balança (um copo ao lado, por exemplo) fica com a estimativa. Número em quilos ("0,532") ou texto com a unidade também vale.
- Se o prato está em cima da balança e o número parece incluí-lo, a IA estima o peso do prato vazio; a tela mostra, e dá para corrigir o peso e o prato ou marcar que o número não inclui o prato.
- Sem balança na foto, "⚖️ Pesei na balança" deixa digitar o peso. Sem visor lido (e na descrição), a bebida começa fora da balança, a não ser que só haja bebida.
- A foto vai maior (1.600 px) para os números do visor saírem legíveis.
- A divisão parte sempre da estimativa da IA, nunca da divisão anterior, para um item pequeno não sumir enquanto o peso é digitado. O que a pessoa digita num item, ou muda pelo Corrigir, fica como está, e o resto do peso é dividido entre os outros; um Corrigir que não mexe na quantidade ("foi frito e não assado") não prende o item. Quem tinha quantidade fica com ao menos 1 g.
- Com o quadro da balança aberto, cada item diz "⚖️ Na balança ✓" ou "⚖️ Fora da balança" (um toque troca; fora dela, volta a estimativa). A bebida incluída em "Esqueci um item" entra fora da balança.

### Minerais e vitaminas (26/12/2026)

Pedido do Rafael: "Já tenho um palpite até nessa parte dos minerais e vitaminas ficou faltando e poderia colocar mais". Escolhas do Claude, a confirmar.

- Entram magnésio, fósforo, selênio, cobre, manganês e as vitaminas B1, B2, B3, B6, B9 (folato), B12, D e E, junto dos que já havia.
- Metas por idade e sexo (DRIs). Selênio com teto de 400 mcg (poucas castanhas-do-pará passam dele). A vitamina D aparece sem cobrança: a maior parte vem do sol.
- ~~Os valores vêm da TACO (magnésio, fósforo, manganês, cobre, B1, B2, B3, B6) e, no que ela não analisou (selênio, B9, B12, D, E e as células vazias), da Tabela de Composição Nutricional dos Alimentos Consumidos no Brasil (IBGE, POF 2008-2009), pelo casamento em `ferramentas/nutrientes_mapa.tsv`. Nunca escritos à mão. No IBGE, "-" é zero nos alimentos cuja referência é o NDSR (o zero exato da publicação) e dado que falta nos outros; na TACO, vazio e "*" são dado que falta, e "Tr" e "NA" são zero. Valores da TACO visivelmente errados (muitas vezes acima do IBGE e dos alimentos parecidos, a ponto de marcar a meta como alcançada: a B1 dos chás, o cobre do mamão formosa, a niacina da cerveja e alguns outros, em `SEM_NA_TACO`) ficam de fora e vale o IBGE. Na receita, se os ingredientes sem o dado de um nutriente somam mais de um quarto das calorias, o que os outros têm continua como mínimo, e no dia a receita conta como sem o dado (❔ quando pesa). A IA e o código de barras trazem o que souberem.~~ (substituída em 27/12/2026)
- Os valores vêm da TACO (magnésio, fósforo, manganês, cobre, B1, B2, B3; a B6, como abaixo, desde 27/12/2026) e, no que ela não analisou (selênio, B9, B12, D, E e as células vazias), da Tabela de Composição Nutricional dos Alimentos Consumidos no Brasil (IBGE, POF 2008-2009), pelo casamento em `ferramentas/nutrientes_mapa.tsv`. Nunca escritos à mão. No IBGE, "-" é zero nos alimentos cuja referência é o NDSR (o zero exato da publicação) e dado que falta nos outros; na TACO, vazio e "*" são dado que falta, e "Tr" e "NA" são zero. Valores da TACO visivelmente errados (muitas vezes acima do IBGE e dos alimentos parecidos, a ponto de marcar a meta como alcançada: a B1 dos chás, o cobre do mamão formosa, a niacina da cerveja e alguns outros, em `SEM_NA_TACO`) ficam de fora e vale o IBGE. Na receita, se os ingredientes sem o dado de um nutriente somam mais de um quarto das calorias, o que os outros têm continua como mínimo, e no dia a receita conta como sem o dado (❔ quando pesa). A IA e o código de barras trazem o que souberem.
- Alimento só vegetal não tem vitamina B12: os de `ferramentas/vegetais.txt` ficam com 0 quando nenhuma tabela a mediu. Fica de fora o que pode levar leite, ovo ou carne (pão francês, biscoito, bolo, massa) e o que costuma ser fortificado (cereal matinal, mingau).
- Se mais de 25% das calorias do dia não têm o dado de um nutriente, ele aparece com ❔ (o total é o mínimo) em vez de ⏳ ou ❌; quem já alcançou o mínimo fica ✅.
- Cartão Nutrientes: fibra, açúcar e sódio abertos; Minerais e Vitaminas fechados, mostrando quantos estão na meta. Os lançamentos da TACO de antes ganham os valores novos.

### Telas menos confusas (26/12/2026)

Pedido do Rafael: "Oq vc melhoraria? Oq vc faria para ficar menos confuso ou melhor o app?" e "Sinta-se livre para modificar, até mesmo layout caso queira". Escolhas do Claude, a confirmar. Nenhuma função saiu.

- Diário nesta ordem: data, avisos, jornada, resumo com a água, jejum (só se estiver contando), refeições, exercícios, nutrientes, ferramentas e o jejum parado. Dia passado sem jornada, jejum e ferramentas.
- A água fica só no resumo, também nos dias passados.
- "+ Comida" virou a barra "Adicionar ao Almoço" (a refeição da hora), acima das abas.
- A frase do resumo não repete o número do anel ("Na faixa ideal! Excelente controle.", "Abaixo da faixa: ainda dá tempo.", "Ficou abaixo da faixa.", "Acima da faixa."); o mínimo de calorias continua com o número. "Um dia fora não estraga nada: o que muda o peso é a média das semanas." só aparece depois de passar da faixa, ou num dia passado abaixo dela. Em "Gastas": "Não muda a meta."
- Jornada em curso em cartão curto (etapa, os 7 dias, semanas boas, hoje e os botões, mantidos; a semana passada só nos 2 primeiros dias da semana), com meta, legenda e trocas em "Detalhes ▾". Na montagem, motivo, troca e fontes em "Por quê e fontes ▾", e o botão de começar fixo embaixo.
- Nutrientes fechado em 2 linhas: os limites ("Açúcar e sódio dentro do limite", "Sódio acima do limite") e os 3 mínimos mais longe ("Falta mais: …"; dia passado, "Ficou mais longe: …"; sem nenhum, "O resto está na meta.", ou "O resto está na meta ou sem dado (❔)." quando falta o dado de algum).
- Refeição vazia sem "0 kcal". O jejum parado se chama "Jejum"; como o cartão muda de lugar, começar e encerrar mostram um aviso curto.
- Adicionar: o rodapé diz o que há na refeição e o que falta no dia; a descrição, "Salvar como…" e o treino abrem com o teclado; as linhas não repetem "TACO"; com o teclado aberto, o rodapé esconde a contagem.
- Peso: ícone de balança na aba; sem peso meta, "Definir" abre o Perfil nos Ajustes; "Sua semana" em linhas curtas, com o texto da OMS em "Sobre a meta de exercício ▾"; o gráfico mostra o maior, o menor e o último peso.
- Ajustes: "Faixa do dia"; a meta explicada como o gasto mais ou menos a fase; chave cadastrada com "Trocar"; Perfil, Atividade, Objetivo e fase, Água e jejum e Lembretes fechados numa linha, abertos no toque (o perfil vazio e a seção com erro abrem sozinhos).

### Média da semana, de onde vem cada nutriente e o "+" direto (27/12/2026)

O Claude ofereceu três melhorias: "Média de 7 dias dos nutrientes, porque um dia só engana", "Tocar num nutriente e ver em quais alimentos ele está" e "O + dos alimentos recentes lançar direto, com Desfazer". Resposta do Rafael: "Pode fazer todos esses". Os detalhes são escolhas do Claude, a confirmar.

- O cartão Nutrientes aberto escolhe entre o dia e a "Média de 7 dias": os 7 dias até o que se vê, sem o de hoje, contando só os dias anotados (3 refeições ou mais, ou pelo menos 60% da meta), como na "Sua semana". É a média por dia, com os mesmos avisos de dado que falta.
- Tocar num nutriente abre "De onde veio": até 6 alimentos com a quantidade e a parte do total do cartão, o resto junto em "Outros alimentos" (também os que são pequenos demais para aparecer pelo nome), e o que está sem o dado (no sódio e no açúcar, o mesmo aviso do cartão).
- Nos mínimos, a janela traz também "Onde tem bastante": comidas do dia a dia de uma lista escolhida, na porção caseira, com peso e calorias; só a que dá pelo menos 10% da meta, uma por família, e nenhuma que faça passar de um limite (selênio e vitamina A), contando o que já foi comido hoje ou, se for maior, o que está em tela. Fica de fora o que saiu na jornada (Eliminar, "Já não faço" e os outros hábitos em eliminar, também no plural e pelo nome do dia a dia: "ovos", "peixe", "carne de porco"). No modo seguro não há lista, só "veja com o seu médico". A vitamina D não sugere leite em pó, que só a tem quando enriquecido.
- O "+" dos recentes e o das refeições salvas lançam na hora a quantidade da linha; os recentes ficam no mesmo lugar enquanto a tela está aberta, e um toque repetido em menos de 1 segundo não lança duas vezes. Na busca e em "Meus alimentos", a linha tem "›" e abre a quantidade. O "Desfazer" tira um lançamento por vez, do último para trás, e o rodapé mostra a quantidade lançada.
- Vitamina B6: a TACO mede só uma das formas (a piridoxina) e marca carne, ovo e feijão como traço. Vale o total da tabela do IBGE nos alimentos que têm o par; sem o par, o traço é dado que falta, e não zero (`SO_PARTE_NA_TACO`).
- A vitamina A da manga Palmer na TACO (393 mcg por 100 g, umas 10 vezes a do IBGE e 5 as das outras mangas) fica de fora (`SEM_NA_TACO`).
- Os lançamentos da TACO usam a fibra, os minerais e as vitaminas da tabela de agora, também os já gravados, para um acerto na tabela valer na média dos dias passados.
