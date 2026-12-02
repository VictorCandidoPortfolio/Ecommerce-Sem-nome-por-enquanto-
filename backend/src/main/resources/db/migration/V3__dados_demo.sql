INSERT INTO permissao VALUES ('GESTAO'), ('CATALOGO'), ('ESTOQUE'), ('PEDIDOS'), ('CAIXA');
INSERT INTO cargo (id,nome) VALUES (1,'Gestão da loja');
INSERT INTO cargo_permissao SELECT 1,codigo FROM permissao;
INSERT INTO caixa (id,nome) VALUES (1,'Caixa principal');
INSERT INTO categoria (id,nome,slug,ordem) VALUES
    (1,'Camisetas','camisetas',1),(2,'Calças','calcas',2),
    (3,'Acessórios','acessorios',3),(4,'Calçados','calcados',4);
INSERT INTO marca (id,nome) VALUES (1,'Vira Rua');
INSERT INTO colecao (id,nome,slug) VALUES (1,'Drop 01 · Concreto Vivo','concreto-vivo');
INSERT INTO produto (id,nome,slug,descricao,marca_id,preco_base,destaque) VALUES
    (1,'Camiseta Asfalto','camiseta-asfalto','Malha encorpada, lavagem estonada e modelagem oversized. Uma peça para acompanhar todos os seus trajetos.',1,119.90,TRUE),
    (2,'Cargo Beco','cargo-beco','Sarja verde oliva, pernas amplas e bolsos utilitários para levar o essencial.',1,249.90,TRUE),
    (3,'Boné Sinal Azul','bone-sinal-azul','Boné de seis painéis em azul cobalto com regulagem traseira.',1,89.90,TRUE),
    (4,'Tênis Contramão','tenis-contramao','Tênis de skate em azul e branco com solado de borracha e língua acolchoada.',1,329.90,TRUE);
INSERT INTO produto_categoria VALUES (1,1),(2,2),(3,3),(4,4);
INSERT INTO produto_colecao VALUES (1,1),(2,1),(3,1),(4,1);
INSERT INTO produto_imagem (produto_id,objeto_key) VALUES
    (1,'/media/camiseta.jpg'),(2,'/media/cargo.jpg'),(3,'/media/bone.jpg'),(4,'/media/tenis.jpg');
INSERT INTO atributo (id,nome) VALUES (1,'Tamanho'),(2,'Cor');
INSERT INTO valor_atributo (id,atributo_id,valor) VALUES
    (1,1,'P'),(2,1,'M'),(3,1,'G'),(4,1,'Único'),(5,1,'37'),(6,1,'38'),(7,1,'39'),(8,1,'40'),
    (9,2,'Preto'),(10,2,'Oliva'),(11,2,'Azul'),(12,2,'Azul e branco');
INSERT INTO variacao (id,produto_id,sku,codigo_barras) VALUES
    (1,1,'VR-CAM-P','7890000000011'),(2,1,'VR-CAM-M','7890000000028'),(3,1,'VR-CAM-G','7890000000035'),
    (4,2,'VR-CAR-P',NULL),(5,2,'VR-CAR-M',NULL),(6,2,'VR-CAR-G',NULL),
    (7,3,'VR-BON-U',NULL),(8,4,'VR-TEN-37',NULL),(9,4,'VR-TEN-38',NULL),
    (10,4,'VR-TEN-39',NULL),(11,4,'VR-TEN-40',NULL);
INSERT INTO variacao_valor VALUES
    (1,1,1),(2,1,2),(3,1,3),(4,1,1),(5,1,2),(6,1,3),
    (7,1,4),(8,1,5),(9,1,6),(10,1,7),(11,1,8),
    (1,2,9),(2,2,9),(3,2,9),(4,2,10),(5,2,10),(6,2,10),(7,2,11),
    (8,2,12),(9,2,12),(10,2,12),(11,2,12);
INSERT INTO estoque (variacao_id,fisico,custo_medio) VALUES
    (1,8,45),(2,12,45),(3,3,45),(4,5,110),(5,1,110),(6,0,110),
    (7,18,NULL),(8,2,150),(9,6,150),(10,7,150),(11,4,150);
INSERT INTO movimento_estoque (variacao_id,tipo,delta_fisico,delta_reservado,motivo)
    SELECT variacao_id,'ENTRADA',fisico,0,'Carga demonstrativa' FROM estoque WHERE fisico > 0;
INSERT INTO regra_frete (nome,cidade,uf,cep_inicio,cep_fim,valor,prazo_dias,minimo_frete_gratis)
    VALUES ('São Paulo capital','São Paulo','SP','01000000','05999999',14.90,3,299.00);
INSERT INTO campanha_cupom (codigo,nome,tipo_desconto,valor,minimo_compra,max_desconto,inicio_em,fim_em,limite_distribuicao)
    VALUES ('VIRARUA10','Boas-vindas','PERCENTUAL',10,80,50,'2020-01-01','2099-12-31',1000);
INSERT INTO banner (id,titulo,objeto_key,destino) VALUES (1,'A rua é nossa.','/media/campanha.jpg','catalogo');
