# Modelagem de dados — Comércio integrado
**Versão 1.0 · MySQL · Modelo lógico relacional**

Este modelo acompanha a especificação de requisitos. Os campos abaixo representam o contrato inicial de persistência, não uma migration pronta. PK = chave primária; FK = chave estrangeira; UQ = unicidade; ? = opcional. Salvo indicação, campos são obrigatórios. Identificadores internos BIGINT; valores BRL DECIMAL(15,2), custo médio DECIMAL(19,6), percentuais DECIMAL(7,4); datas UTC DATETIME(6), datas civis DATE; textos de descrição TEXT; códigos e status VARCHAR com tamanho apropriado. Toda tabela de cadastro possui created_at e updated_at; histórico possui created_at. IDs técnicos externos são strings. Campos JSON são destinados a configurações/snapshots, não substituem as relações centrais.

## 1. Identidade, clientes e funcionários
| Entidade | Campos principais e restrições |
|---|---|
| usuario | id PK, email UQ, senha_hash, nome, telefone?, ativo, email_verificado_em? |
| cliente | id PK, usuario_id FK UQ?, cpf_protegido?, cpf_indice UQ?, nascimento?, genero?; permite cadastro presencial sem login, nome e telefone de contato |
| endereco | id PK, cliente_id FK, cep, logradouro, numero, complemento?, bairro, cidade, uf, pais, destinatario, ativo, principal |
| funcionario | id PK, usuario_id FK UQ, matricula UQ?, ativo |
| cargo | id PK, nome UQ, descricao?, ativo |
| permissao | id PK, codigo UQ, descricao |
| funcionario_cargo | funcionario_id FK, cargo_id FK; PK composta |
| cargo_permissao | cargo_id FK, permissao_id FK; PK composta |
| sessao_auth | id PK, usuario_id FK, refresh_hash UQ, expira_em, revogado_em? |
| token_conta | id PK, usuario_id FK, tipo, token_hash UQ, expira_em, usado_em? |
| meio_pagamento_salvo | id PK, cliente_id FK, provedor, cliente_externo_id, cartao_externo_id, bandeira?, ultimos4?, ativo; UQ provedor + cartao_externo_id |

Cliente presencial sem conta mantém contato próprio; ao vincular conta, verificar identidade e impedir associação indevida. CPF indexável por HMAC com segredo separado, não hash simples; valor protegido com criptografia quando necessário. Não persistir PAN ou CVV. Um endereço principal ativo por cliente, garantido transacionalmente.

## 2. Catálogo
| Entidade | Campos principais e restrições |
|---|---|
| categoria | id PK, pai_id FK categoria?, nome, slug UQ, ativo, ordem |
| marca | id PK, nome UQ, ativo |
| colecao | id PK, nome, slug UQ, ativo, inicio_em?, fim_em? |
| fornecedor | id PK, nome, documento?, email?, telefone?, endereco_texto?, ativo |
| produto | id PK, nome, slug UQ, descricao, marca_id FK?, fornecedor_id FK?, modo_preco, preco_base?, ativo |
| produto_categoria | produto_id FK, categoria_id FK; PK composta |
| produto_colecao | produto_id FK, colecao_id FK; PK composta |
| atributo | id PK, nome UQ, ativo |
| valor_atributo | id PK, atributo_id FK, nome, ordem, ativo; UQ atributo_id + nome |
| produto_atributo | produto_id FK, atributo_id FK; PK composta |
| produto_valor | produto_id FK, valor_atributo_id FK; PK composta; valores permitidos no produto |
| variacao | id PK, produto_id FK, sku UQ, codigo_barras UQ?, chave_combinacao, preco?, ativo, peso_g?, altura_cm?, largura_cm?, comprimento_cm?, limite_baixo?; UQ produto_id + chave_combinacao |
| variacao_valor | variacao_id FK, atributo_id FK, valor_atributo_id FK; PK variacao_id + atributo_id |
| imagem_produto | id PK, produto_id FK, objeto_key, alt?, ordem, capa |
| imagem_variacao | variacao_id PK/FK, objeto_key, alt? |

A variação padrão usa chave de combinação vazia normalizada. A chave das demais é construída ordenando IDs de atributos e valores. Validar que os valores pertencem ao atributo e são permitidos no produto, e que todos os atributos escolhidos estão presentes. FK composta pode reforçar pertinência do valor ao atributo. Produto publicado exige pelo menos uma categoria, uma variação ativa e capa; preço aplicável positivo; uma capa por produto. Não permitir ciclo na árvore de categorias. SKU não deve ser reutilizado após desativação.

## 3. Estoque
| Entidade | Campos principais e restrições |
|---|---|
| estoque | variacao_id PK/FK, fisico INT, reservado INT, custo_medio?, custo_conhecido BOOLEAN, versao BIGINT |
| movimentacao_estoque | id PK, variacao_id FK, tipo, delta_fisico INT, delta_reservado INT, saldo_fisico_apos, saldo_reservado_apos, custo_unitario?, funcionario_id FK?, fornecedor_id FK?, pedido_item_id FK?, reserva_id FK?, pos_venda_item_id FK?, motivo?, origem, chave_idempotencia UQ |
| reserva_estoque | id PK, pedido_item_id FK, quantidade INT, status, expira_em?, consumida_em?, liberada_em?, tentativa INT; UQ pedido_item_id + tentativa |

CHECK físico >= reservado >= 0; disponível calculado, não editável. Reserva ativa única por item (ou nova tentativa depois de liberar a anterior). Reserva aumenta reservado; liberação diminui reservado; consumo diminui físico e reservado; venda imediata diminui físico. Movimentação e alteração de saldo na mesma transação. Baixa por avaria após retorno não aumenta o saldo vendável; registrar ocorrência no pós-venda. Custo médio usa saldo físico antes da entrada; estoque de custo desconhecido não recebe valor artificial.

## 4. Carrinho e marketing
| Entidade | Campos principais e restrições |
|---|---|
| carrinho | id PK, cliente_id FK UQ, versao, atualizado_em |
| carrinho_item | id PK, carrinho_id FK, variacao_id FK, quantidade, ultimo_preco?; UQ carrinho_id + variacao_id |
| campanha_cupom | id PK, nome, tipo_desconto, valor, minimo_compra, max_desconto?, inicio_em, fim_em, limite_distribuicao, publico_tipo, publico_criterios JSON?, canal?, ativa, auto_distribuir |
| campanha_produto | campanha_id FK, produto_id FK; PK composta |
| campanha_categoria | campanha_id FK, categoria_id FK; PK composta |
| campanha_marca | campanha_id FK, marca_id FK; PK composta |
| cupom_cliente | id PK, campanha_id FK, cliente_id FK, codigo UQ, status, distribuido_em, expira_em; UQ campanha_id + cliente_id (uma distribuição por campanha inicialmente) |
| uso_cupom | id PK, cupom_id FK, pedido_id FK UQ, status, desconto, reservado_em, consumido_em?, liberado_em? |

Cupom pode ter várias tentativas históricas, mas no máximo uma utilização ativa/consumida, salvo restituição válida. Restrições dentro do mesmo tipo são OR, entre tipos são AND; categoria inclui descendentes. Público escolhido e elegibilidade devem ser auditáveis. Distribuição e consumo usam locks/transação. Carrinho visitante não precisa de tabela própria inicialmente.

## 5. Pedidos e histórico comercial
| Entidade | Campos principais e restrições |
|---|---|
| pedido | id PK, numero UQ, cliente_id FK?, funcionario_id FK?, sessao_caixa_id FK?, canal, modalidade, status, moeda, subtotal, desconto_total, frete, total, criado_em, pago_em?, concluido_em?, cliente_snapshot JSON?, endereco_snapshot JSON?, versao |
| pedido_item | id PK, pedido_id FK, variacao_id FK, sku_snapshot, nome_snapshot, atributos_snapshot JSON, categoria_snapshot JSON?, marca_snapshot?, quantidade, preco_unitario, desconto_rateado, total, custo_unitario_snapshot? |
| pedido_status_historico | id PK, pedido_id FK, anterior?, novo, usuario_id FK?, origem, motivo?, ocorrido_em |
| pagamento | id PK, pedido_id FK, provedor, metodo, status, valor, moeda, parcelas?, juros?, taxa?, id_externo?, chave_idempotencia UQ, expira_em?, aprovado_em?, referencia_manual?; UQ provedor + id_externo |
| webhook_recebido | id PK, provedor, evento_externo_id, recurso_externo_id?, tipo, payload_minimizado JSON, status, recebido_em, processado_em?, tentativas, ultimo_erro?; UQ provedor + evento_externo_id |
| reembolso | id PK, pagamento_id FK, pos_venda_id FK?, valor, status, id_externo?, chave_idempotencia UQ, motivo, solicitado_em, processado_em?; UQ pagamento_id + id_externo |

Total = subtotal − desconto + frete. Juros do provedor separados do valor comercial conforme responsabilidade e contrato. Valores da venda e dos itens são snapshots, inclusive dados necessários à análise histórica. Cliente obrigatório em canal online; funcionário e sessão de caixa obrigatórios na venda PDV. Pagamentos aprovados alocados devem cobrir o total; excedente é conciliação, não receita. Permitir múltiplas tentativas e pagamentos combinados no PDV. Pagamento tardio não pode reabrir pedido cancelado automaticamente sem nova reserva e transição válida. Reembolso parcial não excede saldo reembolsável. Eventos do provedor podem chegar fora de ordem: consultar estado atual e validar transição.

## 6. Logística
| Entidade | Campos principais e restrições |
|---|---|
| regra_frete | id PK, nome, cidade, uf, bairro?, cep_inicio?, cep_fim?, valor, prazo_dias, minimo_frete_gratis?, prioridade, ativa |
| entrega | id PK, pedido_id FK UQ, regra_frete_id FK?, modalidade, status, prazo_previsto?, transportadora?, rastreio?, custo_real?, despachado_em?, entregue_em?, responsavel_id FK? |

Uma entrega por pedido na primeira versão. Regras de frete por especificidade e prioridade; rejeitar ambiguidades na mesma prioridade. Endereço histórico no pedido. Retirada presencial não cobra frete e não exige endereço. Despacho/retirada consome reserva na mesma transação da mudança de estado.

## 7. Frente de caixa
| Entidade | Campos principais e restrições |
|---|---|
| caixa | id PK, nome UQ, ativo |
| sessao_caixa | id PK, caixa_id FK, funcionario_id FK, status, saldo_inicial, aberto_em, fechado_em?, fechado_por_id FK?, observacao? |
| movimento_caixa | id PK, sessao_id FK, tipo, metodo, valor, pagamento_id FK?, reembolso_id FK?, funcionario_id FK, motivo?, chave_idempotencia UQ, ocorrido_em |
| conferencia_caixa | id PK, sessao_id FK, metodo, esperado, informado, divergencia, justificativa?; UQ sessao_id + metodo |

Somente uma sessão aberta por caixa; um operador responsável por sessão inicialmente. Suprimentos/sangrias impactam dinheiro físico, recebimentos eletrônicos apenas conferência por método. Troco não é receita: registrar valor líquido em dinheiro; valor recebido/troco podem ser metadados de pagamento. Estorno de venda de caixa já fechado é vinculado à venda original e registrado na sessão que efetivamente movimentar dinheiro, se houver. Fechamento congela conferência.

## 8. Pós-venda
| Entidade | Campos principais e restrições |
|---|---|
| pos_venda | id PK, pedido_id FK, tipo, status, motivo, solicitado_por_id FK?, responsavel_id FK?, justificativa_decisao?, novo_pedido_id FK?, solicitado_em, finalizado_em? |
| pos_venda_item | id PK, pos_venda_id FK, pedido_item_id FK, quantidade, valor_reembolso, quantidade_recebida, quantidade_reintegrada, quantidade_avariada, condicao?, conferido_em? |
| pos_venda_historico | id PK, pos_venda_id FK, anterior?, novo, usuario_id FK?, motivo?, ocorrido_em |

Quantidade acumulada devolvida ou comprometida em solicitações ativas não pode superar quantidade vendida. Conferência separa mercadoria vendável de avariada. Troca vincula novo pedido e não altera a venda original. Reembolso financeiro pode ocorrer independentemente da reintegração do estoque, conforme situação e política aplicável. Tratar reembolsos por pagamento original; somatório de reembolsos ativos/processados não excede valor aprovado.

## 9. Administração e infraestrutura
| Entidade | Campos principais e restrições |
|---|---|
| configuracao_loja | id PK, nome, contato JSON, politicas JSON, parametros_operacionais JSON, atualizado_por FK?; registro único |
| banner | id PK, titulo, objeto_key, destino?, ordem, ativo, inicio_em?, fim_em? |
| destaque_produto | produto_id PK/FK, ordem, ativo |
| relatorio_salvo | id PK, funcionario_id FK, nome, definicao JSON, compartilhado |
| notificacao | id PK, tipo, titulo, mensagem, referencia_tipo?, referencia_id?, urgente, criado_em |
| notificacao_destinatario | notificacao_id FK, usuario_id FK, lida_em?; PK composta |
| auditoria | id PK, usuario_id FK?, acao, entidade, entidade_id?, anterior JSON?, posterior JSON?, motivo?, correlation_id, ocorrido_em |
| outbox_evento | id PK, tipo, agregado_tipo, agregado_id, payload JSON, status, tentativas, disponivel_em, processado_em?, ultimo_erro?, chave_idempotencia UQ |

Credenciais AWS/Mercado Pago em secret store ou variáveis protegidas, não em JSON de configuração. Relatórios são consultas sobre dados operacionais e snapshots, sem tabelas de agregação obrigatórias inicialmente. Notificações e outbox têm consumidores idempotentes. Auditoria sem segredos; retenção definida por política.

## 10. Cardinalidades principais
- Usuario 1 : 0..1 Cliente; Usuario 1 : 0..1 Funcionário. Funcionário N : N Cargo; Cargo N : N Permissão.
- Categoria 0..1 pai : N filhas. Produto N : N Categoria e Coleção; Marca e Fornecedor 1 : N Produto (opcionais).
- Produto 1 : N Variação; Variação N : N Valor de atributo com um valor por atributo; Variação 1 : 1 Estoque; Estoque 1 : N Movimentação.
- Cliente 1 : N Endereço, Pedido e Cupom; Cliente 1 : 0..1 Carrinho; Carrinho 1 : N Item.
- Pedido 1 : N Item, Pagamento e Histórico; Item 1 : N Reserva; Pedido 1 : 0..1 Entrega; Pagamento 1 : N Reembolso.
- Campanha 1 : N Cupom; Cupom 1 : N Uso histórico; Pedido 1 : 0..1 Uso de cupom.
- Caixa 1 : N Sessão; Sessão 1 : N Pedido, Movimento e Conferência.
- Pedido 1 : N Pós-venda; Pós-venda 1 : N Item e Histórico; PedidoItem 1 : N PósVendaItem.

## 11. Índices e integridade
Índices adicionais: produto(ativo, nome), variacao(produto_id, ativo), movimentacao_estoque(variacao_id, created_at), pedido(canal, status, criado_em), pedido(cliente_id, criado_em), pagamento(pedido_id, status), reserva_estoque(status, expira_em), cupom_cliente(cliente_id, status, expira_em), pos_venda(status, solicitado_em), outbox_evento(status, disponivel_em), auditoria(entidade, entidade_id, ocorrido_em). FKs indexadas. Evitar CASCADE DELETE em pedidos, estoque, pagamentos, auditoria e pós-venda; cascata apenas em dados transitórios quando apropriado. Campos monetários não negativos, quantidades positivas, percentual entre 0 e 100; deltas assinados. Constraints entre linhas exigem transações e validações de serviço, não apenas CHECK. Dados históricos não devem depender do estado atual do catálogo.

## 12. Estratégia transacional
Checkout: bloquear carrinho e variações por ID crescente, recalcular, validar frete e cupom, inserir pedido, itens, reservas, movimentos e outbox; commit; iniciar chamada externa idempotente. Webhook: validar autenticidade, persistir evento único, consultar pagamento, bloquear pedido e registros relevantes, atualizar estados e cupom; commit e publicar notificações. Expiração: bloquear pedido e reserva, verificar estado de pagamento local e conciliar quando incerto; liberar apenas não pagos. Despacho: consumir reserva e atualizar pedido/entrega atomicamente. PDV: bloquear sessão e variações, validar pagamentos e concluir venda com movimentos. Retorno: validar quantidade, registrar conferência e reintegração exatamente uma vez. Chamadas externas não devem ficar dentro de transações com locks prolongados. Retentativas com backoff e fila de falhas para intervenção.

## 13. Ordem sugerida de migrations Flyway
V1 identidade e permissões; V2 catálogo e imagens; V3 estoque e fornecedores (fornecedor antes do produto); V4 carrinho e campanhas; V5 caixa e pedidos; V6 pagamentos e reservas; V7 logística e pós-venda; V8 movimentações com FKs completas e administração; V9 índices e dados iniciais. Ajustar dependências circulares adicionando FKs após criação das tabelas. A modelagem é lógica; DDL, entidades JPA, nomes finais e testes de migrations serão elaborados na implementação. Não foi executada contra um MySQL real.
