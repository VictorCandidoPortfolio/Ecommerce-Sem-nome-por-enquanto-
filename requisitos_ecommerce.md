# Especificação de requisitos — Comércio integrado
**Versão 1.0 · 01/12/2026 · Base para implementação**

## 1. Visão e escopo
Produto comercial independente para varejo de roupas e acessórios, inicialmente com uma unidade física, loja virtual e frente de caixa (PDV). Uma instalação e banco por cliente. A identidade visual da vitrine será implementada por código para cada cliente, reutilizando serviços e lógica de negócio; a gestão será padronizada. Não haverá SaaS, multi-tenancy ou editor visual de temas. Marketplaces e emissão fiscal integrada ficam para versões posteriores. A operação comercial deve cumprir as obrigações fiscais por meios externos enquanto não houver integração.

## 2. Arquitetura
Backend Java/Spring Boot, monólito modular, REST, Spring Security, MySQL e Flyway. Dois frontends Angular independentes: vitrine com SSR como proposta para SEO e gestão responsiva com PWA como opção de instalação. Docker/Compose para desenvolvimento e empacotamento; AWS para produção, com EC2 e S3 como opções iniciais, HTTPS, backups e monitoramento. GitHub Actions para CI/CD; OpenAPI para contratos; JUnit, Mockito e Testcontainers para testes. Mercado Pago Checkout Bricks como integração inicial, com credenciais de teste. Credenciais privadas somente no servidor. Monorepo com backend, storefront, admin e infrastructure. Módulos: identidade, catálogo, estoque, clientes, carrinho, marketing, vendas, pagamentos, logística, caixa, pós-venda, relatórios, conteúdo, auditoria e integrações.

## 3. Requisitos funcionais
### RF01 — Identidade e acesso
Clientes podem navegar e montar carrinho sem autenticação, mas precisam de conta para concluir compra online. Cadastro: nome, e-mail único, telefone, senha, CPF na compra, endereço na entrega; gênero e data de nascimento opcionais. Verificação de e-mail, recuperação de senha, edição de dados, solicitação de exclusão, múltiplos endereços e cartões tokenizados quando suportados. Funcionários têm cargos personalizados, permissões granulares e contas desativáveis. A autorização é aplicada no backend, não apenas na interface. No PDV, identificação do cliente é opcional, exceto para cupom pessoal.
### RF02 — Catálogo
Cadastrar nome, descrição, categoria hierárquica, capa, carrossel, status, preço, marca, coleções e fornecedor opcional. Categorias podem ter vários níveis, sem ciclos; marcas e coleções são independentes. Produto pode pertencer a múltiplas categorias e coleções. Atributos dinâmicos (cor, tamanho etc.) possuem valores cadastráveis; combinações podem ser geradas e selecionadas. Toda mercadoria vendável tem uma variação, inclusive uma padrão quando não existem atributos. Cada variação possui SKU único (gerado ou manual), capa, código de barras opcional único, estoque próprio e limite de estoque baixo. Preço único no produto ou preço obrigatório em cada variação; vitrine mostra “a partir de” quando houver diferença. Peso e dimensões opcionais. Desativação em vez de apagar dados referenciados. Imagens armazenadas fora do banco, com referências e ordem.
### RF03 — Estoque e fornecedores
Estoque físico, reservado e disponível por variação; disponível = físico − reservado. Total do produto é derivado da soma das variações. Entradas, saídas, perdas, ajustes, reservas e liberações são registradas em histórico imutável, com data, origem, quantidade, responsável e motivo quando manual. Ajustes não podem reduzir físico abaixo do reservado. Estoque indisponível bloqueia vendas em todos os canais; variação esgotada é desabilitada, card cinza somente quando todas estiverem indisponíveis. Cadastro de fornecedores e associação opcional ao produto; custo unitário opcional nas entradas. Custo médio ponderado sobre saldo físico existente, não sobre todo o histórico. Se custo for desconhecido, não assumir zero; sinalizar margem incompleta até regularização.
### RF04 — Vitrine e conteúdo
Catálogo, busca, filtros por atributos, categorias, marca, coleção e disponibilidade; detalhes do produto com seleção de variação e imagens; carrinho, checkout e área pessoal com pedidos, acompanhamento, notificações e contatos. Gestão altera banners, destaques, coleções promocionais, redes sociais, contatos e políticas; design e layout permanecem no código.
### RF05 — Carrinho
Persistente por cliente, sem reserva de estoque. Visitante usa carrinho local, mesclado no login sem duplicar itens além da quantidade disponível. Ao abrir e finalizar, validar disponibilidade, atividade, preço e cupons. Informar alterações; itens indisponíveis precisam ser removidos e quantidades insuficientes corrigidas antes do pagamento. Backend recalcula todos os valores. Após compra aprovada, retirar apenas os itens comprados; tentativa recusada mantém carrinho.
### RF06 — Cupons e descontos
Campanhas de valor fixo ou percentual, validade, quantidade distribuída, mínimo de compra, desconto máximo opcional, público (novos, recorrentes, inativos, todos ou seleção manual), restrições por produtos, categorias, marcas e canal. Distribuição salva na conta; uma utilização por cupom individual, um cupom por venda. Distribuição futura a novos elegíveis respeita limite. Base de cálculo: subtotal elegível de mercadorias, após descontos manuais, sem frete; desconto limitado ao subtotal elegível. No PDV, desconto manual por permissão, sem acumular com cupom por padrão. Reservar cupom junto ao pedido e consumir após pagamento aprovado; liberar em falha ou cancelamento integral, se ainda válido, sem duplicar. Devolução parcial não restitui cupom; ratear desconto entre itens proporcionalmente, ajustando centavos.
### RF07 — Pedidos online
Conta e endereço válidos, área de entrega atendida e valores confirmados. Criar pedido aguardando pagamento, reservar itens atomicamente, iniciar pagamento. Após aprovação, pedido aguardando aceite; funcionário aceita, prepara, despacha e conclui entrega. Aceitação automática pode ser configurada, desativada inicialmente. Histórico de estados registra data e autor. Pedido contém número público único, canal, itens, preços, descontos, custos, dados de entrega e snapshots históricos. Cliente acompanha em sua conta. Pedido pago não depende do navegador para avançar.
### RF08 — Pagamentos
PIX e crédito via Mercado Pago; débito online somente se suportado pela conta e integração. Parcelamento configurável conforme provedor, juros informados antes de confirmar. PDV registra PIX, crédito, débito e dinheiro manualmente, incluindo pagamentos combinados; não presume integração com maquininha. Pagamentos e reembolsos têm estados próprios e múltiplas tentativas por pedido. Validar assinatura de webhook e consultar provedor, conferir referência, moeda e valor; deduplicar eventos e usar idempotência nas operações externas. Nunca armazenar PAN completo ou CVV; guardar apenas referências tokenizadas autorizadas e metadados mascarados. Pagamento duplicado ou tardio segue conciliação e estorno, sem criar saída de estoque duplicada.
### RF09 — Entrega
Inicialmente entrega local/regional com regras configuráveis por cidade, bairro ou faixa de CEP, valor e prazo; região sem regra é bloqueada. Frete grátis configurável por subtotal mínimo. Endereço e frete são congelados no pedido. Painel gerencia entregas, responsável, prazo, transportadora e rastreamento opcional. Loja virtual somente entrega; PDV permite retirada imediata ou encomenda presencial para retirada/entrega posterior. Notificar mudanças de estado dentro do site; e-mail transacional como complemento proposto, WhatsApp fora do início.
### RF10 — PDV e caixa
Interface dedicada, busca por nome, SKU e código de barras. Abertura com saldo inicial; vendas exigem sessão aberta e conexão ao servidor. Seleção obrigatória de variação, cliente opcional, descontos autorizados, pagamentos combinados, cálculo de troco. Sangria e suprimento com motivo. Fechamento informa valores por meio de pagamento, compara esperado e declarado, registra divergência. Um operador responsável por sessão de caixa inicialmente, com múltiplos caixas possíveis. Comprovante não fiscal digital e impressão pelo navegador. Vendas imediatas efetivam saída ao concluir; encomendas pagas mantêm reserva até retirada/expedição. Caixa não deve incluir pagamentos online no dinheiro físico.
### RF11 — Pós-venda
Solicitações de cancelamento, devolução, troca ou reembolso com motivo, itens e quantidades. Antes do despacho, cancelar e liberar reserva; se pago, solicitar reembolso. Após despacho, acompanhar retorno quando aplicável; estoque disponível só é recomposto após recebimento e inspeção, salvo liberação de reserva ainda não despachada. Avarias não entram no saldo vendável. Devoluções parciais permitidas; reembolso limitado ao montante pago e ainda não devolvido, considerando rateio e frete conforme política e direitos aplicáveis. Troca gera devolução e nova venda vinculada, com diferença de valor registrada. Fluxo administrativo não pode impedir direitos legais; política de troca presencial sem defeito é configurável e deve ser publicada antes da operação.
### RF12 — Gestão e relatórios
Dashboard com vendas do dia e período, produtos mais vendidos, baixo estoque e indicadores por canal. Relatórios configuráveis com métricas, agrupamentos, período, produtos, categorias, marcas, funcionário, forma de pagamento, faixa etária, gênero e região; salvar configurações e exportar CSV/Excel. Separar vendas brutas, descontos, reembolsos, receita de frete, taxas e custo de mercadorias; margem estimada não equivale a lucro líquido. Dados desconhecidos explicitados. Sem contas a pagar, folha ou contabilidade completa. Fornecedores são cadastro auxiliar, não módulo completo de compras.
### RF13 — Notificações e auditoria
Central administrativa por permissão, com aviso sonoro para novo pedido pago e solicitações urgentes de pós-venda. Alertas de baixo estoque, divergência de caixa e falhas de integração. Notificações lidas por destinatário. Auditoria append-only de vendas, preços, custos, estoque, descontos, reembolsos, cancelamentos, caixa, permissões, configurações e desativação; antes/depois quando pertinente, sem segredos ou dados de cartão.
### RF14 — Evolução
Registrar canal de venda, SKU estável, identificador externo por integração futura e eventos de domínio. Marketplaces não integram a primeira versão; não criar dependências de APIs específicas nas regras centrais. Fiscal integrado também posterior.

## 4. Regras críticas e decisões adotadas
| ID | Regra |
|---|---|
| RN01 | Quantidades inteiras positivas; disponível nunca negativo. Bloqueio transacional por variação em ordem estável para evitar concorrência. |
| RN02 | Reserva inicial de 15 minutos para checkout, configurável e alinhada à expiração do PIX/provedor. Expiração libera apenas reservas não pagas. |
| RN03 | Pagamento tardio: bloquear pedido, tentar reservar novamente atomicamente; se impossível, iniciar reembolso e alertar gestão. Nunca confirmar venda sem estoque. |
| RN04 | Pagamento aprovado mantém reserva; despacho ou retirada converte reserva em saída física uma única vez. |
| RN05 | Uma venda presencial concluída exige pagamento registrado e saldo disponível; caixa fechado não recebe novas vendas. |
| RN06 | Valores monetários em BigDecimal/DECIMAL, BRL, duas casas, HALF_UP; cálculo e rateio reproduzíveis no servidor. |
| RN07 | Alterações de catálogo não reescrevem venda histórica. Cancelamentos são eventos compensatórios, não exclusões. |
| RN08 | Pedido, pagamento, reserva e pós-venda possuem estados distintos; transições autorizadas e auditadas. |
| RN09 | Reembolso e reintegração de mercadoria são eventos separados, idempotentes. |
| RN10 | Senhas com hash adaptativo; CPF e dados pessoais protegidos e acesso limitado. |
| RN11 | A mesma campanha não distribui mais cupons que seu limite, mesmo com concorrência. |
| RN12 | Custo de aquisição registrado na venda é o custo médio vigente na saída; provisório enquanto reservado. |

## 5. Estados e transições
Pedido online: AGUARDANDO_PAGAMENTO → AGUARDANDO_ACEITE → ACEITO → EM_PREPARO → A_CAMINHO → ENTREGUE. Antes da expedição pode ser CANCELADO mediante regra de pagamento; após envio, pós-venda é entidade própria. PDV imediato: AGUARDANDO_PAGAMENTO → CONCLUIDO; encomenda presencial segue preparo e RETIRADO ou ENTREGUE. Pagamento: PENDENTE → APROVADO, RECUSADO, EXPIRADO ou CANCELADO; aprovado pode evoluir para REEMBOLSO_PENDENTE, PARCIALMENTE_REEMBOLSADO, REEMBOLSADO ou EM_CONTESTACAO. Reserva: ATIVA → CONSUMIDA ou LIBERADA; paga permanece ativa sem prazo de checkout. Pós-venda: SOLICITADO → EM_ANALISE → APROVADO ou RECUSADO (com motivo legalmente adequado); quando necessário AGUARDANDO_RETORNO → RECEBIDO → CONFERIDO → FINALIZADO. Reembolso tem estado próprio PENDENTE, PROCESSADO ou FALHOU. Transições inválidas retornam erro e não alteram dados.

## 6. Requisitos não funcionais
- Segurança: HTTPS, hash de senha, tokens de curta duração e renovação revogável, controle de acesso no servidor, limitação de tentativas, validação de entradas, segredos fora do código, logs sem dados sensíveis.
- Consistência: transações MySQL, constraints, idempotência, controle de concorrência e tarefas recuperáveis; chamadas externas fora de transações longas, com outbox e retentativas.
- Privacidade: minimização de dados, política de privacidade, acesso restrito e procedimentos de correção/exclusão com retenção legal; gênero e nascimento opcionais.
- Operação: backups automatizados e testes de restauração, monitoramento, alertas, ambientes separados e migrations versionadas. Metas sugeridas: backup diário e restauração testada antes da produção.
- Usabilidade: vitrine responsiva e acessível, PDV otimizado para teclado/leitor, mensagens claras, gestão responsiva; cache PWA não deve permitir confirmar vendas offline.
- Qualidade: testes unitários, integração com MySQL real, contratos de pagamento simulados, E2E dos fluxos críticos e CI com build/testes antes de deploy.

## 7. Critérios de aceitação prioritários
| Cenário | Resultado esperado |
|---|---|
| Duas vendas disputam a última unidade | Apenas uma reserva efetivada; outra recebe indisponibilidade. |
| PIX expira | Reserva e cupom liberados uma única vez. |
| Webhook duplicado | Nenhuma cobrança, saída ou atualização duplicada. |
| Pagamento tardio sem saldo | Pedido em conciliação e reembolso solicitado. |
| Venda física com item reservado online | Bloqueio quando saldo disponível insuficiente. |
| Alteração de preço no carrinho | Aviso e confirmação antes do pagamento. |
| Devolução parcial | Valor proporcional correto; estoque apenas após conferência. |
| Funcionário sem permissão | API rejeita ação mesmo se chamada diretamente. |
| Fechamento com divergência | Valores e motivo registrados sem alterar histórico. |
| Produto sem custo | Relatório sinaliza margem incompleta. |
| CEP fora da cobertura | Checkout bloqueado antes de cobrar. |

## 8. Fases de implementação
1. Fundação: repositório, Docker, migrations, autenticação, permissões, CI.
2. Catálogo, fornecedores, imagens, estoque e auditoria.
3. Vitrine, clientes, carrinho, cupons e conteúdo.
4. Checkout, Mercado Pago, reservas, pedidos, logística e notificações.
5. PDV, caixa, pós-venda e relatórios.
6. Testes de concorrência, segurança, deploy AWS, backups e homologação comercial.
7. Evolução: fiscal e marketplaces quando houver demanda e acesso validado.

## 9. Premissas que ainda exigem validação antes da produção
A aprovação geral permitiu adotar padrões iniciais para questões que não tinham resposta específica: reserva de 15 minutos, entrega local/regional, caixa com operador responsável, cupom não cumulativo, aceite manual, custo médio, cartão salvo via provedor, e-mail complementar e encomendas no PDV. São decisões de projeto reversíveis. Taxas, parcelamento, métodos de débito, tokenização e prazos reais dependem da conta Mercado Pago e homologação. Área de entrega, política de trocas, obrigações fiscais, retenção de dados e infraestrutura AWS devem ser validadas com o lojista e profissionais responsáveis. Este documento não é parecer jurídico nem especificação de API externa validada.
