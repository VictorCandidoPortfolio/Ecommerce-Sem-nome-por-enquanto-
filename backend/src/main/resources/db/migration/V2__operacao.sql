CREATE TABLE caixa (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL UNIQUE);
CREATE TABLE sessao_caixa (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, caixa_id BIGINT NOT NULL, funcionario_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL, saldo_inicial DECIMAL(15,2) NOT NULL, observacao VARCHAR(255),
    aberto_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), fechado_em DATETIME(6),
    caixa_aberto BIGINT GENERATED ALWAYS AS (CASE WHEN status='ABERTO' THEN caixa_id END) STORED UNIQUE,
    FOREIGN KEY (caixa_id) REFERENCES caixa(id), FOREIGN KEY (funcionario_id) REFERENCES funcionario(id),
    CHECK (saldo_inicial >= 0)
);
CREATE TABLE conferencia_caixa (
    sessao_id BIGINT NOT NULL, metodo VARCHAR(20) NOT NULL,
    esperado DECIMAL(15,2) NOT NULL, informado DECIMAL(15,2) NOT NULL,
    divergencia DECIMAL(15,2) NOT NULL, justificativa VARCHAR(255),
    PRIMARY KEY (sessao_id,metodo), FOREIGN KEY (sessao_id) REFERENCES sessao_caixa(id)
);
CREATE TABLE regra_frete (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL,
    cidade VARCHAR(100) NOT NULL, uf CHAR(2) NOT NULL, bairro VARCHAR(80), cep_inicio CHAR(8), cep_fim CHAR(8),
    valor DECIMAL(15,2) NOT NULL, prazo_dias INT NOT NULL, minimo_frete_gratis DECIMAL(15,2),
    prioridade INT NOT NULL DEFAULT 0, ativa BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE campanha_cupom (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, codigo VARCHAR(30) NOT NULL UNIQUE, nome VARCHAR(100) NOT NULL,
    tipo_desconto VARCHAR(15) NOT NULL, valor DECIMAL(15,2) NOT NULL, minimo_compra DECIMAL(15,2) NOT NULL,
    max_desconto DECIMAL(15,2), inicio_em DATETIME(6) NOT NULL, fim_em DATETIME(6) NOT NULL,
    limite_distribuicao INT NOT NULL, ativa BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE cupom_cliente (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, campanha_id BIGINT NOT NULL, cliente_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL, UNIQUE (campanha_id,cliente_id),
    FOREIGN KEY (campanha_id) REFERENCES campanha_cupom(id), FOREIGN KEY (cliente_id) REFERENCES cliente(id)
);
CREATE TABLE pedido (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, numero VARCHAR(30) NOT NULL UNIQUE,
    cliente_id BIGINT, funcionario_id BIGINT, sessao_caixa_id BIGINT,
    chave_idempotencia CHAR(36) NOT NULL UNIQUE,
    canal VARCHAR(10) NOT NULL, modalidade VARCHAR(20) NOT NULL, status VARCHAR(35) NOT NULL,
    moeda CHAR(3) NOT NULL DEFAULT 'BRL', subtotal DECIMAL(15,2) NOT NULL,
    desconto_total DECIMAL(15,2) NOT NULL, frete DECIMAL(15,2) NOT NULL, total DECIMAL(15,2) NOT NULL,
    cliente_snapshot JSON, endereco_snapshot JSON, criado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reserva_expira_em DATETIME(6), pago_em DATETIME(6), concluido_em DATETIME(6),
    FOREIGN KEY (cliente_id) REFERENCES cliente(id), FOREIGN KEY (funcionario_id) REFERENCES funcionario(id),
    FOREIGN KEY (sessao_caixa_id) REFERENCES sessao_caixa(id),
    INDEX (canal,status,criado_em), INDEX (cliente_id,criado_em), INDEX (status,reserva_expira_em),
    CHECK (subtotal >= 0 AND desconto_total BETWEEN 0 AND subtotal AND frete >= 0 AND total = subtotal-desconto_total+frete)
);
CREATE TABLE pedido_item (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_id BIGINT NOT NULL, variacao_id BIGINT NOT NULL,
    sku_snapshot VARCHAR(60) NOT NULL, nome_snapshot VARCHAR(100) NOT NULL, atributos_snapshot JSON NOT NULL,
    quantidade INT NOT NULL, preco_unitario DECIMAL(15,2) NOT NULL,
    desconto_rateado DECIMAL(15,2) NOT NULL, total DECIMAL(15,2) NOT NULL, custo_unitario_snapshot DECIMAL(19,6),
    FOREIGN KEY (pedido_id) REFERENCES pedido(id), FOREIGN KEY (variacao_id) REFERENCES variacao(id),
    UNIQUE (pedido_id,variacao_id), CHECK (quantidade > 0 AND total >= 0)
);
CREATE TABLE pedido_status_historico (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_id BIGINT NOT NULL, anterior VARCHAR(35), novo VARCHAR(35) NOT NULL,
    usuario_id BIGINT, origem VARCHAR(20) NOT NULL, motivo VARCHAR(255),
    ocorrido_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (pedido_id) REFERENCES pedido(id), FOREIGN KEY (usuario_id) REFERENCES usuario(id)
);
CREATE TABLE pagamento (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_id BIGINT NOT NULL, provedor VARCHAR(30) NOT NULL,
    metodo VARCHAR(20) NOT NULL, status VARCHAR(30) NOT NULL, valor DECIMAL(15,2) NOT NULL,
    moeda CHAR(3) NOT NULL DEFAULT 'BRL', chave_idempotencia CHAR(36) NOT NULL UNIQUE,
    expira_em DATETIME(6), aprovado_em DATETIME(6),
    FOREIGN KEY (pedido_id) REFERENCES pedido(id), INDEX (pedido_id,status), CHECK (valor >= 0)
);
CREATE TABLE uso_cupom (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, cupom_id BIGINT NOT NULL, pedido_id BIGINT NOT NULL UNIQUE,
    status VARCHAR(20) NOT NULL, desconto DECIMAL(15,2) NOT NULL,
    FOREIGN KEY (cupom_id) REFERENCES cupom_cliente(id), FOREIGN KEY (pedido_id) REFERENCES pedido(id)
);
CREATE TABLE reserva_estoque (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_item_id BIGINT NOT NULL, quantidade INT NOT NULL,
    status VARCHAR(20) NOT NULL, expira_em DATETIME(6),
    FOREIGN KEY (pedido_item_id) REFERENCES pedido_item(id), INDEX (status,expira_em), CHECK (quantidade > 0)
);
CREATE TABLE entrega (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_id BIGINT NOT NULL UNIQUE, regra_frete_id BIGINT NOT NULL,
    status VARCHAR(25) NOT NULL, prazo_previsto DATE NOT NULL, rastreio VARCHAR(120),
    despachado_em DATETIME(6), entregue_em DATETIME(6),
    FOREIGN KEY (pedido_id) REFERENCES pedido(id), FOREIGN KEY (regra_frete_id) REFERENCES regra_frete(id)
);
CREATE TABLE movimento_estoque (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, variacao_id BIGINT NOT NULL, pedido_id BIGINT, usuario_id BIGINT,
    tipo VARCHAR(20) NOT NULL, delta_fisico INT NOT NULL, delta_reservado INT NOT NULL, motivo VARCHAR(255),
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (variacao_id) REFERENCES variacao(id), FOREIGN KEY (pedido_id) REFERENCES pedido(id),
    FOREIGN KEY (usuario_id) REFERENCES usuario(id), INDEX (variacao_id,created_at)
);
CREATE TABLE movimento_caixa (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, sessao_id BIGINT NOT NULL, funcionario_id BIGINT NOT NULL, pagamento_id BIGINT,
    tipo VARCHAR(20) NOT NULL, metodo VARCHAR(20) NOT NULL, valor DECIMAL(15,2) NOT NULL, motivo VARCHAR(255),
    ocorrido_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (sessao_id) REFERENCES sessao_caixa(id), FOREIGN KEY (funcionario_id) REFERENCES funcionario(id),
    FOREIGN KEY (pagamento_id) REFERENCES pagamento(id)
);
CREATE TABLE pos_venda (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pedido_id BIGINT NOT NULL, solicitado_por_id BIGINT NOT NULL,
    tipo VARCHAR(20) NOT NULL, status VARCHAR(20) NOT NULL, motivo VARCHAR(255) NOT NULL, decisao VARCHAR(255),
    solicitado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), finalizado_em DATETIME(6),
    FOREIGN KEY (pedido_id) REFERENCES pedido(id), FOREIGN KEY (solicitado_por_id) REFERENCES usuario(id)
);
CREATE TABLE pos_venda_item (
    pos_venda_id BIGINT NOT NULL, pedido_item_id BIGINT NOT NULL, quantidade INT NOT NULL,
    valor_reembolso DECIMAL(15,2), quantidade_reintegrada INT NOT NULL DEFAULT 0,
    PRIMARY KEY (pos_venda_id,pedido_item_id), FOREIGN KEY (pos_venda_id) REFERENCES pos_venda(id),
    FOREIGN KEY (pedido_item_id) REFERENCES pedido_item(id), CHECK (quantidade > 0)
);
CREATE TABLE reembolso (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, pagamento_id BIGINT NOT NULL, pos_venda_id BIGINT,
    valor DECIMAL(15,2) NOT NULL, status VARCHAR(20) NOT NULL, motivo VARCHAR(255) NOT NULL,
    chave_idempotencia CHAR(36) NOT NULL UNIQUE, criado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (pagamento_id) REFERENCES pagamento(id), FOREIGN KEY (pos_venda_id) REFERENCES pos_venda(id)
);
CREATE TABLE auditoria (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, usuario_id BIGINT, acao VARCHAR(40) NOT NULL, entidade VARCHAR(40) NOT NULL,
    entidade_id BIGINT, anterior JSON, posterior JSON, motivo VARCHAR(255),
    ocorrido_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    INDEX (entidade,entidade_id,ocorrido_em)
);
CREATE TABLE banner (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, titulo VARCHAR(100) NOT NULL, objeto_key VARCHAR(255) NOT NULL,
    destino VARCHAR(100), ativo BOOLEAN NOT NULL DEFAULT TRUE
);
CREATE TABLE notificacao (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, usuario_id BIGINT, pedido_id BIGINT,
    titulo VARCHAR(120) NOT NULL, mensagem VARCHAR(255) NOT NULL, lida_em DATETIME(6),
    criado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (usuario_id) REFERENCES usuario(id), FOREIGN KEY (pedido_id) REFERENCES pedido(id)
);
