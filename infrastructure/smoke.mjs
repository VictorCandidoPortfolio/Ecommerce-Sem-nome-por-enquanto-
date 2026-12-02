import assert from 'node:assert/strict';
import { randomUUID, randomInt } from 'node:crypto';

const base = process.env.API_URL ?? 'http://localhost:8082';
const tag = randomUUID().slice(0,8);
const adminEmail = process.env.DEMO_ADMIN_EMAIL ?? 'gestao@virarua.test';
const adminPassword = process.env.DEMO_ADMIN_PASSWORD ?? 'ViraRua!2026';

async function request(method,path,{ token,body,expected=200 }={}) {
  const headers = { ...(token ? { Authorization:'Bearer '+token } : {}), ...(body ? { 'Content-Type':'application/json' } : {}) };
  const response = await fetch(base+path,{ method,headers,body:body ? JSON.stringify(body) : undefined,signal:AbortSignal.timeout(15_000) });
  const raw = await response.text();
  assert.equal(response.status,expected,method+' '+path+' → '+raw);
  if (!raw) return undefined;
  return response.headers.get('content-type')?.includes('json') ? JSON.parse(raw) : raw;
}

const endpoints = (token) => ({
  get: (path,expected) => request('GET','/api'+path,{token,expected}),
  post: (path,body,expected) => request('POST','/api'+path,{token,body,expected}),
  put: (path,body,expected) => request('PUT','/api'+path,{token,body,expected})
});

function demoCpf() {
  const digits = [...String(randomInt(100000000,999999999))].map(Number);
  for (const index of [9,10]) {
    digits.push(digits.reduce((sum,digit,i)=>sum+digit*(index+1-i),0)*10%11%10);
  }
  return digits.join('');
}

const addr = { cep:'01001-000',logradouro:'Praça da Sé',numero:'1',complemento:'',bairro:'Sé',cidade:'São Paulo',uf:'SP',destinatario:'Cliente de teste' };
const anonymous = endpoints();
await request('GET','/actuator/health');
const publicCatalog = await anonymous.get('/catalogo/produtos');
assert.ok(publicCatalog.some(p=>p.slug==='camiseta-asfalto'));
await anonymous.get('/gestao/pedidos',401);
const staff = endpoints((await anonymous.post('/auth/gestao',{email:adminEmail,senha:adminPassword})).token);
const initialRegister = await staff.get('/gestao/caixa');
assert.ok(!initialRegister.aberto,'Feche a sessão de caixa de teste antes de iniciar.');

const spec = { nome:'Produto de teste '+tag,slug:'teste-'+tag,descricao:'Item temporário cadastrado na verificação',marcaId:1,fornecedorId:null,
  precoBase:89.90,ativo:false,destaque:false,categorias:[3],colecoes:[],imagens:[] };
const {id:product} = await staff.post('/gestao/produtos',spec,201);
const {id:variant} = await staff.post('/gestao/produtos/'+product+'/variacoes',
  {sku:'TESTE-'+tag,codigoBarras:null,preco:null,ativo:true,valores:[],limiteBaixo:1},201);
const enable = {...spec,ativo:true};
await staff.put('/gestao/produtos/'+product,enable);
await staff.post('/gestao/estoque/'+variant,{quantidade:2,motivo:'Carga do cenário de teste',custoEntrada:30},204);

async function customer(suffix) {
  const session=await anonymous.post('/auth/cadastro',{ nome:'Cliente de teste '+suffix,email:tag+'-'+suffix+'@example.test',
    telefone:'11999990000',senha:'AcessoDemo-42' },201);
  return { api:endpoints(session.token),cpf:demoCpf() };
}

async function cart(client,quantity,confirmarPrecos=false) {
  return client.api.put('/carrinho',{itens:[{variacaoId:variant,quantidade:quantity}],confirmarPrecos});
}

async function quote(client,cupom=null,endereco=addr,expected=200) {
  return client.api.post('/checkout/cotacao',{endereco,cupom},expected);
}

function checkout(client,price,cupom=null,chave=randomUUID(),expected=201) {
  return client.api.post('/checkout',{endereco:addr,cupom,cpf:client.cpf,metodo:'PIX',total:price.total,chave},expected);
}

function resolve(client,order,resultado) {
  return client.api.post('/pedidos/'+order.id+'/pagamento-demo',{resultado});
}

async function stock() {
  return (await staff.get('/gestao/estoque')).find(p=>p.id===product).variacoes.find(v=>v.id===variant);
}

const first=await customer('principal');
await first.api.get('/gestao/pedidos',403);
const merged = await first.api.post('/carrinho/mesclar',{itens:[{variacaoId:variant,quantidade:4,precoVisto:89.90}]});
assert.equal(merged[0].quantidade,2);
await quote(first,null,{...addr,cep:'20000-000'},400);
await staff.put('/gestao/produtos/'+product,{...enable,precoBase:99.90});
await quote(first,null,addr,409);
await cart(first,2,true);
const coupon='VIRARUA10';
const price=await quote(first,coupon);
assert.equal(price.total,194.72);
assert.equal(price.desconto,19.98);
const attempt=await checkout(first,price,coupon);
assert.equal((await stock()).reservado,2);
assert.equal((await resolve(first,attempt,'RECUSAR')).status,'CANCELADO');
assert.equal((await stock()).reservado,0);
assert.equal((await first.api.get('/carrinho'))[0].quantidade,2);
const checkoutKey=randomUUID();
const paid=await checkout(first,price,coupon,checkoutKey);
assert.equal((await checkout(first,price,coupon,checkoutKey)).id,paid.id);
assert.equal((await resolve(first,paid,'APROVAR')).status,'AGUARDANDO_ACEITE');
assert.equal((await resolve(first,paid,'APROVAR')).historico.length,2);
assert.equal((await first.api.get('/carrinho')).length,0);
assert.equal((await stock()).fisico,2);

await staff.post('/gestao/caixa/abrir',{saldoInicial:50});
const sale = { itens:[{variacaoId:variant,quantidade:1}],pagamentos:[{metodo:'DINHEIRO',valor:100}],desconto:0,chave:randomUUID() };
await staff.post('/gestao/pdv/vendas',sale,409);
for (const next of ['ACEITO','EM_PREPARO','A_CAMINHO','ENTREGUE']) {
  const order=await staff.post('/gestao/pedidos/'+paid.id+'/status',{status:next,rastreio:next==='A_CAMINHO'?'ROTA-TESTE':null});
  assert.equal(order.status,next);
}
assert.equal((await stock()).fisico,0);
const toReturn=await first.api.post('/pedidos/'+paid.id+'/pos-venda',
  {tipo:'DEVOLUCAO',motivo:'Teste de devolução parcial',itemId:paid.itens[0].id,quantidade:1},201);
await staff.post('/gestao/pos-venda/'+toReturn.id,{acao:'APROVAR',motivo:null,unidadesVendaveis:null},204);
assert.equal((await stock()).fisico,0);
await staff.post('/gestao/pos-venda/'+toReturn.id,{acao:'CONFERIR',motivo:null,unidadesVendaveis:1},204);
assert.equal((await stock()).fisico,1);
const inspected=(await first.api.get('/pos-venda')).find(r=>r.id===toReturn.id);
assert.equal(inspected.reembolso,89.91);

const [a,b]=await Promise.all([customer('disputa-a'),customer('disputa-b')]);
await Promise.all([cart(a,1),cart(b,1)]);
const [priceA,priceB]=await Promise.all([quote(a),quote(b)]);
const attemptConcurrent=(client,quoted)=>checkout(client,quoted).then(order=>({client,order})).catch(error=>{
  assert.equal(error.actual,409);
  return null;
});
const outcomes=await Promise.all([attemptConcurrent(a,priceA),attemptConcurrent(b,priceB)]);
const winners=outcomes.filter(Boolean);
assert.equal(winners.length,1);
assert.equal((await stock()).reservado,1);
await resolve(winners[0].client,winners[0].order,'CANCELAR');
const sold=await staff.post('/gestao/pdv/vendas',sale,201);
assert.equal(sold.total,99.90);
assert.equal(sold.troco,0.10);
assert.equal((await staff.post('/gestao/pdv/vendas',sale,201)).id,sold.id);
assert.equal((await stock()).disponivel,0);

const close={dinheiro:150,pix:0,credito:0,debito:0,motivo:null};
await staff.post('/gestao/caixa/fechar',close,400);
const closed=await staff.post('/gestao/caixa/fechar',{...close,motivo:'Diferença do cenário de teste'});
assert.equal(closed.aberto,false);
assert.equal(closed.conferencia.find(r=>r.metodo==='DINHEIRO').divergencia,0.10);
assert.match(await staff.get('/gestao/vendas.csv'),new RegExp(sold.numero));
assert.ok((await staff.get('/gestao/auditoria')).length>0);
assert.ok((await first.api.get('/notificacoes')).length>0);

await staff.put('/gestao/produtos/'+product,{...enable,ativo:false,precoBase:99.90});
console.log('Fluxos verificados: autorização, carrinho, preço, frete, cupom, reserva concorrente, pagamento idempotente, entrega, devolução, PDV, caixa e CSV.');
