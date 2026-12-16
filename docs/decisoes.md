# Decisões de regras de negócio

As decisões foram fornecidas pelo responsável pelo projeto. O JSON original está em `decisoes_contas.json`.

| Regra | Decisão | Descrição |
| --- | --- | --- |
| RN-001 | Manter | Registrar receitas e despesas com descrição, valor e data. |
| RN-002 | Manter | Distinguir lançamento único, fixo e parcelado. |
| RN-003 | Manter | Guardar situação pago ou pendente. |
| RN-004 | Implementar | Guardar separadamente data de vencimento e liquidação. |
| RN-005 | Implementar | Associar lançamento a uma conta ou cartão. |
| RN-006 | Implementar | Classificar receita e despesa por categoria. |
| RN-007 | Implementar | Guardar observações do lançamento. |
| RN-008 | Não fazer | Associar várias tags ao lançamento. |
| RN-009 | Implementar | Anexar comprovantes ao lançamento. |
| RN-010 | Implementar | Permitir consultar lançamentos de um período. |
| RN-011 | Implementar | Filtrar lançamentos por tipo, situação, conta, cartão, categoria e tags. |
| RN-012 | Manter | Editar um lançamento manual. |
| RN-013 | Ajustar ao Organizze | Editar somente a ocorrência ou a ocorrência e as próximas. |
| RN-014 | Implementar | Permitir editar ou excluir a série inteira quando a API oferecer esse escopo. |
| RN-015 | Implementar | Excluir lançamento manual com escopo de ocorrência ou próximas. |
| RN-016 | Implementar | Operações em massa sobre lançamentos selecionados. |
| RN-017 | Implementar | Duplicar lançamento manual. |
| RN-018 | Implementar | Validar descrição, data e valor no servidor. |
| RN-019 | Implementar | Definir política de valores positivos, zero e estornos. |
| RN-020 | Implementar | Preservar precisão monetária nas operações. |
| RN-021 | Implementar | Garantir atomicidade na criação ou edição de séries. |
| RN-022 | Ajustar ao Organizze | Lançamento fixo se repete segundo uma periodicidade. |
| RN-023 | Ajustar ao Organizze | Recorrência sem término definido na API. |
| RN-024 | Implementar | Lançamento parcelado tem quantidade finita. |
| RN-025 | Ajustar ao Organizze | Informar valor total da compra parcelada e distribuí-lo. |
| RN-026 | Implementar | Distribuir a sobra da divisão não exata na primeira parcela. |
| RN-027 | Implementar | Exibir número e total de parcelas. |
| RN-028 | Implementar | Manter vínculo entre ocorrências da série. |
| RN-029 | Ajustar ao Organizze | Tratar dias 29, 30 e 31 em meses curtos. |
| RN-030 | Ajustar ao Organizze | Manter séries consistentes ao cruzar dezembro e janeiro. |
| RN-031 | Implementar | Editar futuras preservando datas individuais. |
| RN-032 | Implementar | Não alterar parcelas já liquidadas sem política explícita. |
| RN-033 | Implementar | Cadastrar e manter contas financeiras. |
| RN-034 | Implementar | Registrar saldo inicial da conta manual. |
| RN-035 | Implementar | Escolher se conta participa do saldo geral. |
| RN-036 | Implementar | Arquivar conta somente quando saldo for zero. |
| RN-037 | Implementar | Ajustar saldo de conta por lançamento da diferença. |
| RN-038 | Implementar | Transferência identifica conta de origem e de destino. |
| RN-039 | Implementar | Transferência gera saída na origem e entrada no destino. |
| RN-040 | Implementar | Transferência não compõe gastos por categoria. |
| RN-041 | Implementar | Permitir transferência recorrente ou parcelada no fluxo manual. |
| RN-042 | Implementar | Transferências futuras em contas conectadas têm restrições. |
| RN-043 | Manter | Cadastrar cartão com nome, limite, fechamento e vencimento. |
| RN-044 | Implementar | Vincular conta de pagamento ao cartão manual. |
| RN-045 | Implementar | Arquivar e desarquivar cartões. |
| RN-046 | Implementar | Excluir cartão manual após arquivar, considerando os vínculos. |
| RN-047 | Ajustar ao Organizze | Vincular compra à fatura usando data da compra e ciclo. |
| RN-048 | Manter | Manter uma fatura por cartão e competência. |
| RN-049 | Implementar | Definir fechamento, vencimento e tratamento do próprio dia de corte. |
| RN-050 | Manter | Consultar lançamentos de uma fatura específica. |
| RN-051 | Ajustar ao Organizze | Mover lançamento de cartão manual para fatura anterior ou seguinte. |
| RN-052 | Implementar | Mover lançamento conectado para fatura adjacente ou ocultá-lo do cálculo. |
| RN-053 | Manter | Somar despesas e abater créditos para apurar saldo de fatura. |
| RN-054 | Ajustar ao Organizze | Mostrar total da fatura e saldo em aberto separadamente. |
| RN-055 | Ajustar ao Organizze | Apresentar limite disponível e total das faturas. |
| RN-056 | Implementar | Registrar pagamento vinculado à fatura com data e valor. |
| RN-057 | Implementar | Associar pagamento da fatura a uma conta de origem. |
| RN-058 | Ajustar ao Organizze | Representar pagamentos separadamente dos créditos de compra. |
| RN-059 | Implementar | Exibir situação de pagamento da fatura a partir dos pagamentos. |
| RN-060 | Implementar | Definir tratamento de pagamento parcial, excedente e estorno. |
| RN-061 | Ajustar ao Organizze | Transportar saldo não pago e tratar juros do rotativo. |
| RN-062 | Implementar | Evitar gerar dívida duplicada ao repetir a operação de transporte. |
| RN-063 | Implementar | Separar regime de caixa do regime de competência. |
| RN-064 | Ajustar ao Organizze | No fluxo de caixa, compras no cartão afetam o caixa no pagamento da fatura. |
| RN-065 | Implementar | No relatório por categoria, considerar despesas e receitas na data de competência. |
| RN-066 | Implementar | Permitir visualizar cartão pela data da compra ou da fatura no relatório de categorias. |
| RN-067 | Implementar | Excluir transferências do relatório de categorias. |
| RN-068 | Implementar | Filtrar relatório por categoria, conta, cartão e estado de pagamento. |
| RN-069 | Implementar | Calcular totais previstos e realizados por período. |
| RN-070 | Manter | Saldo projetado incorpora saldo anterior e entradas/saídas previstas. |
| RN-071 | Implementar | Saldo geral considera lançamentos marcados como pagos, inclusive futuros. |
| RN-072 | Implementar | Relatórios por categoria oferecem gráficos e evolução temporal. |
| RN-073 | Implementar | Limite de gastos é definido por categoria e mês. |
| RN-074 | Implementar | Limite de gastos considera despesas pagas na competência, inclusive cartão. |
| RN-075 | Implementar | Somar os limites das categorias principais sem somar novamente subcategorias. |
| RN-076 | Implementar | Mostrar previsão opcional de despesas pendentes no limite de gastos. |
| RN-077 | Implementar | Copiar limites de meses anteriores para o mês selecionado. |
| RN-078 | Implementar | Criar e editar categorias com nome e cor. |
| RN-079 | Implementar | Permitir subcategorias vinculadas a uma categoria principal. |
| RN-080 | Implementar | Arquivar e desarquivar categorias. |
| RN-081 | Implementar | Ao excluir categoria, reatribuir seus lançamentos a uma substituta. |
| RN-082 | Implementar | Na interface web, arquivar antes de excluir categoria e tratar subcategorias. |
| RN-083 | Não fazer | Importar arquivo OFX para conta ou cartão manual e revisar antes de confirmar. |
| RN-084 | Não fazer | Sugerir correspondências entre extrato e lançamentos existentes. |
| RN-085 | Não fazer | Permitir ignorar itens e criar apenas os novos selecionados na importação. |
| RN-086 | Não fazer | Oferecer sugestões de categoria e descrição na importação. |
| RN-087 | Não fazer | Conectar contas e cartões pelo consentimento do titular via Open Finance. |
| RN-088 | Não fazer | Restringir edição de valor, data e origem de lançamento conectado. |
| RN-089 | Não fazer | Conciliar previsto manual com movimentação recebida após revisão do usuário. |
| RN-090 | Não fazer | Permitir desfazer conciliação de previsto com lançamento conectado. |
| RN-091 | Não fazer | Evitar duplicidade de parcelas quando o banco fornece apenas faturas atuais. |
| RN-092 | Não fazer | Desconectar integração preservando o registro de conexão conforme a API. |
| RN-093 | Implementar | Listar faturas do cartão por intervalo ou ano e detalhar compras e pagamentos. |
| RN-094 | Implementar | Buscar e filtrar lançamentos do cartão. |
| RN-095 | Não fazer | Exportar ou imprimir uma fatura. |
| RN-096 | Não fazer | Configurar alertas e consultar atividades. |
| RN-097 | Implementar | Excluir movimentações mantendo contas, cartões e categorias, com confirmação. |
| RN-098 | Não fazer | Consultar instituições suportadas e gerenciar conexões bancárias. |
| RN-099 | Implementar | Consultar usuários e espaços financeiros na API. |
| RN-100 | Não fazer | Autenticar a API Organizze com e-mail e chave via HTTP Basic sobre HTTPS. |
| RN-101 | Não fazer | Exigir User-Agent identificado na integração com Organizze. |
| RN-102 | Não fazer | Respeitar chave somente leitura e respostas 401, 403 e 422 da API externa. |
| RN-103 | Não fazer | Paginar consultas externas com Link e intervalo explícito. |
| RN-104 | Implementar | Consultar saldos agregados por período e conta na API. |
| RN-105 | Manter | Proteger operações por autenticação. |
| RN-106 | Implementar | Isolar dados de cada usuário ou espaço financeiro. |
| RN-107 | Manter | Fornecer atualização do aplicativo Android por versão ativa. |
| RN-108 | Manter | Disponibilizar verificação de saúde da aplicação. |
| RN-109 | Implementar | Manter histórico e rastreabilidade de alterações financeiras. |
| RN-110 | Ajustar ao Organizze | Expressar valores monetários da API Organizze em centavos inteiros, salvo campos específicos. |
| RN-111 | Não fazer | Usar HTTPS e JSON ao integrar com a API oficial. |
| RN-112 | Implementar | Consultar movimentações sem período explícito usa o mês atual na API. |
| RN-113 | Implementar | Consultar faturas sem período explícito usa o ano atual na API. |
| RN-114 | Implementar | A listagem de faturas não inclui compras e pagamentos, disponíveis no detalhe. |
| RN-115 | Implementar | A API permite consultar ocorrências de uma série com paginação. |
| RN-116 | Não fazer | A API de cartões expõe rede e opção de atualização de faturas desde uma data. |
| RN-117 | Implementar | A API de contas distingue tipos checking, savings, other e credit_card. |
| RN-118 | Implementar | A API de categorias aceita categoria pai e cor. |
| RN-119 | Implementar | A API de saldos aceita agrupamento diário, semanal, mensal ou anual. |

## Referências

- [API pública do Organizze](https://developers.organizze.com.br/)
- [Central de ajuda do Organizze](https://ajuda.organizze.com.br/)

A implementação é independente. As decisões de não fazer excluem integrações bancárias, tags, OFX e os demais recursos indicados na tabela.
