CREATE TABLE usuario (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    email VARCHAR(254) NOT NULL UNIQUE,
    senha_hash VARCHAR(100) NOT NULL,
    nome VARCHAR(100) NOT NULL,
    telefone VARCHAR(25),
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE cliente (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    usuario_id BIGINT NOT NULL UNIQUE,
    cpf_indice CHAR(64) UNIQUE,
    FOREIGN KEY (usuario_id) REFERENCES usuario(id)
);

CREATE TABLE funcionario (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    usuario_id BIGINT NOT NULL UNIQUE,
    ativo BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (usuario_id) REFERENCES usuario(id)
);

CREATE TABLE cargo (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(80) NOT NULL UNIQUE);
CREATE TABLE permissao (codigo VARCHAR(40) PRIMARY KEY);
CREATE TABLE funcionario_cargo (
    funcionario_id BIGINT NOT NULL, cargo_id BIGINT NOT NULL,
    PRIMARY KEY (funcionario_id, cargo_id),
    FOREIGN KEY (funcionario_id) REFERENCES funcionario(id),
    FOREIGN KEY (cargo_id) REFERENCES cargo(id)
);
CREATE TABLE cargo_permissao (
    cargo_id BIGINT NOT NULL, permissao_codigo VARCHAR(40) NOT NULL,
    PRIMARY KEY (cargo_id, permissao_codigo),
    FOREIGN KEY (cargo_id) REFERENCES cargo(id),
    FOREIGN KEY (permissao_codigo) REFERENCES permissao(codigo)
);

CREATE TABLE sessao_auth (
    token_hash CHAR(64) PRIMARY KEY,
    usuario_id BIGINT NOT NULL,
    expira_em DATETIME(6) NOT NULL,
    FOREIGN KEY (usuario_id) REFERENCES usuario(id),
    INDEX (expira_em)
);

CREATE TABLE endereco (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    cliente_id BIGINT NOT NULL,
    cep CHAR(8) NOT NULL, logradouro VARCHAR(130) NOT NULL, numero VARCHAR(25) NOT NULL,
    complemento VARCHAR(80), bairro VARCHAR(80) NOT NULL, cidade VARCHAR(80) NOT NULL,
    uf CHAR(2) NOT NULL, destinatario VARCHAR(100) NOT NULL,
    FOREIGN KEY (cliente_id) REFERENCES cliente(id)
);

CREATE TABLE categoria (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    pai_id BIGINT, nome VARCHAR(100) NOT NULL, slug VARCHAR(100) NOT NULL UNIQUE,
    ordem INT NOT NULL DEFAULT 0, ativo BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (pai_id) REFERENCES categoria(id)
);
CREATE TABLE marca (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL UNIQUE);
CREATE TABLE colecao (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL, slug VARCHAR(100) NOT NULL UNIQUE);
CREATE TABLE fornecedor (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL, email VARCHAR(254));

CREATE TABLE produto (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(100) NOT NULL, slug VARCHAR(110) NOT NULL UNIQUE,
    descricao TEXT NOT NULL, marca_id BIGINT, fornecedor_id BIGINT, preco_base DECIMAL(15,2),
    ativo BOOLEAN NOT NULL DEFAULT TRUE, destaque BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
    FOREIGN KEY (marca_id) REFERENCES marca(id), FOREIGN KEY (fornecedor_id) REFERENCES fornecedor(id),
    CHECK (preco_base >= 0), INDEX (ativo,nome)
);
CREATE TABLE produto_categoria (
    produto_id BIGINT NOT NULL, categoria_id BIGINT NOT NULL, PRIMARY KEY (produto_id,categoria_id),
    FOREIGN KEY (produto_id) REFERENCES produto(id), FOREIGN KEY (categoria_id) REFERENCES categoria(id)
);
CREATE TABLE produto_colecao (
    produto_id BIGINT NOT NULL, colecao_id BIGINT NOT NULL, PRIMARY KEY (produto_id,colecao_id),
    FOREIGN KEY (produto_id) REFERENCES produto(id), FOREIGN KEY (colecao_id) REFERENCES colecao(id)
);
CREATE TABLE produto_imagem (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, produto_id BIGINT NOT NULL,
    objeto_key VARCHAR(255) NOT NULL, ordem INT NOT NULL DEFAULT 0,
    FOREIGN KEY (produto_id) REFERENCES produto(id), UNIQUE (produto_id,ordem)
);

CREATE TABLE atributo (id BIGINT PRIMARY KEY AUTO_INCREMENT, nome VARCHAR(60) NOT NULL UNIQUE);
CREATE TABLE valor_atributo (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, atributo_id BIGINT NOT NULL, valor VARCHAR(80) NOT NULL,
    UNIQUE (atributo_id,valor), UNIQUE (id,atributo_id), FOREIGN KEY (atributo_id) REFERENCES atributo(id)
);
CREATE TABLE variacao (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, produto_id BIGINT NOT NULL, sku VARCHAR(60) NOT NULL UNIQUE,
    codigo_barras VARCHAR(60) UNIQUE, preco DECIMAL(15,2), ativo BOOLEAN NOT NULL DEFAULT TRUE,
    FOREIGN KEY (produto_id) REFERENCES produto(id), CHECK (preco >= 0), INDEX (produto_id,ativo)
);
CREATE TABLE variacao_valor (
    variacao_id BIGINT NOT NULL, atributo_id BIGINT NOT NULL, valor_id BIGINT NOT NULL,
    PRIMARY KEY (variacao_id,atributo_id), FOREIGN KEY (variacao_id) REFERENCES variacao(id),
    FOREIGN KEY (valor_id,atributo_id) REFERENCES valor_atributo(id,atributo_id)
);

CREATE TABLE estoque (
    variacao_id BIGINT PRIMARY KEY, fisico INT NOT NULL DEFAULT 0, reservado INT NOT NULL DEFAULT 0,
    limite_baixo INT NOT NULL DEFAULT 3, custo_medio DECIMAL(19,6),
    FOREIGN KEY (variacao_id) REFERENCES variacao(id),
    CHECK (fisico >= reservado AND reservado >= 0 AND limite_baixo >= 0),
    CHECK (custo_medio >= 0)
);

CREATE TABLE carrinho (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, cliente_id BIGINT NOT NULL UNIQUE,
    atualizado_em DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (cliente_id) REFERENCES cliente(id)
);
CREATE TABLE carrinho_item (
    carrinho_id BIGINT NOT NULL, variacao_id BIGINT NOT NULL, quantidade INT NOT NULL, ultimo_preco DECIMAL(15,2),
    PRIMARY KEY (carrinho_id,variacao_id), FOREIGN KEY (carrinho_id) REFERENCES carrinho(id),
    FOREIGN KEY (variacao_id) REFERENCES variacao(id), CHECK (quantidade BETWEEN 1 AND 99)
);
