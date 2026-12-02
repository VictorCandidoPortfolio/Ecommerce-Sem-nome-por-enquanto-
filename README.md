# Vira Rua

Protótipo de comércio integrado para uma loja de roupas, calçados e acessórios. A vitrine Angular com SSR e a gestão Angular instalável compartilham uma API Spring Boot e o estoque do MySQL. A marca, a modelo e as imagens do catálogo foram criadas para a demonstração.

## Executar com Docker

Na raiz do projeto, com o Docker Desktop em execução:

```powershell
docker compose up -d --build --wait
```

No Windows, se o projeto estiver dentro do OneDrive e o Docker retornar `invalid file request Dockerfile`, use:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\infrastructure\subir-windows.ps1
```

O script usa um contexto de build temporário fora da pasta sincronizada. Os comandos `docker compose ps`, `logs` e `down` continuam disponíveis na raiz do projeto.

| Interface | Endereço padrão |
| --- | --- |
| Vitrine | [localhost:8080](http://localhost:8080/) |
| Gestão e PDV | [localhost:8081](http://localhost:8081/) |
| API OpenAPI | [localhost:8082/swagger-ui/index.html](http://localhost:8082/swagger-ui/index.html) |

Entre na gestão com `gestao@virarua.test` e senha `ViraRua!2026`. Na vitrine, crie a sua própria conta de teste.

O Compose inclui defaults de demonstração e escuta apenas na interface local. Para definir portas e segredos do ambiente, copie `.env.example` para `.env` antes da primeira inicialização do banco. As credenciais iniciais do operador são usadas no cadastro da conta. `docker compose down` para a pilha e preserva o volume do MySQL.

## Demonstrar uma compra

1. Abra um produto, selecione uma variação e adicione à sacola. A sacola de visitante é mesclada ao entrar na conta.
2. No checkout, use um endereço fictício em **São Paulo / SP**, com CEP `01001-000` e CPF de teste `123.456.789-09`. O frete é de R$ 14,90 para a área atendida, com previsão de três dias e gratuidade a partir de R$ 299 de subtotal. O cupom `VIRARUA10` aplica 10% a partir de R$ 80, limitado a R$ 50 e a um uso por cliente.
3. Calcule o total e confirme o pedido. Escolha aprovação ou recusa na tela de pagamento de teste. A aprovação mantém o estoque reservado até o despacho. A recusa devolve a disponibilidade e mantém a sacola.
4. Na gestão, abra **Pedidos** e percorra aceite, preparo, despacho e entrega. Em **Minha conta**, acompanhe o histórico e solicite cancelamento antes do despacho ou devolução de um item recebido.
5. Na gestão, abra uma **Sessão de caixa**. Em **Frente de caixa**, adicione itens pelo nome, SKU ou código de barras e registre a venda com um ou mais meios. Confira o comprovante e feche o caixa com os valores por meio de pagamento.

## Estrutura

| Pasta | Conteúdo |
| --- | --- |
| `storefront/` | Vitrine Angular com SSR, detalhe de produto, sacola, checkout e conta |
| `admin/` | Gestão Angular com PWA, catálogo, conteúdo, pedidos, estoque, pós-venda, PDV e exportação CSV |
| `backend/` | API Java 21 e Spring Boot, Spring Security, transações e migrations Flyway |
| `infrastructure/` | Imagens dos frontends, proxy e teste de integração HTTP |

O projeto segue a [especificação](requisitos_ecommerce.md), a [modelagem lógica](modelagem_dados.md) e o [DER](diagrama_entidades.svg) para os fluxos demonstráveis. O backend usa as relações do modelo para persistir SKU, saldo físico e reservado, pedidos, pagamentos, histórico e caixa. O custo permanece desconhecido quando faltar informação, com indicação no painel.

## Verificar os fluxos

Com a pilha em execução e o caixa fechado, rode com Node.js 24:

```powershell
node infrastructure/smoke.mjs
```

O script grava dados de teste no banco configurado e cobre permissões, mesclagem da sacola, atualização de preço, cobertura do frete, cupom, concorrência pela última unidade, idempotência, despacho, devolução parcial, PDV, divergência de caixa e CSV. O workflow de CI usa o mesmo teste contra a pilha Docker. Para compilar os frontends diretamente, use `npm ci` e `npm run build`.

## Escopo do protótipo

Pix, crédito online e reembolsos são simulados. O PDV registra pagamentos informados pelo operador e emite comprovante não fiscal. A campanha de cupom e a cobertura inicial são carregadas pelas migrations, e o operador demonstra uma venda presencial imediata.

Mercado Pago, webhooks e conciliação externa, verificação e recuperação de conta por e-mail, gestão de cargos pela interface, campanhas segmentadas, encomendas do PDV, troca vinculada a nova venda, relatórios avançados e implantação na AWS ficam para a evolução do sistema.
