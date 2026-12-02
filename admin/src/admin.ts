import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AfterSale, Api, Banner, CartQuantity, currency, message, Order, Product, References, searchKey, Session, status, User, Variant } from '../../shared/api';

type Tab = 'dashboard'|'pedidos'|'catalogo'|'estoque'|'pdv'|'caixa'|'pos-venda'|'conteudo'|'auditoria';
type Method = 'DINHEIRO'|'PIX'|'CREDITO'|'DEBITO';
type ProductForm = { nome:string; slug:string; descricao:string; marcaId:number|null; fornecedorId:number|null; precoBase:number|null;
  ativo:boolean; destaque:boolean; categorias:number[]; colecoes:number[]; imagens:string };
type VariantForm = { sku:string; codigoBarras:string; preco:number|null; ativo:boolean; valores:Record<number,number|null>; limiteBaixo:number };
type StockLog = { tipo:string; fisico:number; reservado:number; motivo:string; criadoEm:string; responsavel?:string };
type Audit = { id:number; acao:string; entidade:string; entidadeId:number; motivo?:string; ocorridoEm:string; nome?:string };
type RegisterSession = {
  aberto:boolean; nome?:string; saldoInicial?:number; esperado?:Record<Method,number>;
  movimentos?:{ tipo:string; metodo:Method; valor:number; motivo?:string }[];
  conferencia?:{ metodo:Method; esperado:number; informado:number; divergencia:number; justificativa?:string }[];
};
type Metrics = { pedidos:number; bruto:number; descontos:number; frete:number; pago:number; reembolsos:number; custoConhecido:number; unidadesSemCusto:number };
type Dashboard = {
  hoje:Metrics; periodo:Metrics; canais:{canal:string;pedidos:number;valor:number}[]; aguardandoAceite:number;
  destaques:{nome:string;unidades:number}[]; baixoEstoque:{nome:string;sku:string;disponivel:number}[];
};
type StockRow = { product:Product; variant:Variant };
const METHODS: Method[] = ['DINHEIRO','PIX','CREDITO','DEBITO'];
const cleanProduct = ():ProductForm => ({nome:'',slug:'',descricao:'',marcaId:1,fornecedorId:null,precoBase:null,ativo:false,destaque:false,categorias:[],colecoes:[],imagens:''});
const cleanVariant = ():VariantForm => ({sku:'',codigoBarras:'',preco:null,ativo:true,valores:{},limiteBaixo:3});
const emptyPayments = ():Record<Method,number> => ({DINHEIRO:0,PIX:0,CREDITO:0,DEBITO:0});

@Component({selector:'vr-admin',imports:[FormsModule],templateUrl:'./admin.html'})
export class Admin {
  private readonly api = inject(Api);
  readonly user = signal<User|null>(null);
  readonly tab = signal<Tab>('dashboard');
  readonly busy = signal(false);
  readonly error = signal('');
  readonly success = signal('');
  readonly online = signal(navigator.onLine);
  readonly dashboard = signal<Dashboard|null>(null);
  readonly products = signal<Product[]>([]);
  readonly posProducts = signal<Product[]>([]);
  readonly refs = signal<References>({ categorias:[],marcas:[],colecoes:[],atributos:[] });
  readonly orders = signal<Order[]>([]);
  readonly order = signal<Order|null>(null);
  readonly afterSales = signal<AfterSale[]>([]);
  readonly audit = signal<Audit[]>([]);
  readonly register = signal<RegisterSession|null>(null);
  readonly search = signal('');
  readonly posTerm = signal('');
  readonly cart = signal<(CartQuantity & { nome:string; sku:string; preco:number; disponivel:number })[]>([]);
  readonly receipt = signal<Order|null>(null);
  readonly editProduct = signal<number|null|undefined>(undefined);
  readonly editVariant = signal<{product:number;variant:number|null}|null>(null);
  readonly editStock = signal<StockRow|null>(null);
  readonly stockLog = signal<StockLog[]>([]);
  readonly selectedRequest = signal<number|null>(null);
  readonly methods = METHODS;
  readonly navigation: {id:Tab;label:string;icon:string;permission?:string}[] = [
    {id:'dashboard',label:'Visão geral',icon:'◫'},
    {id:'pedidos',label:'Pedidos',icon:'▤',permission:'PEDIDOS'},
    {id:'catalogo',label:'Catálogo',icon:'▦',permission:'CATALOGO'},
    {id:'estoque',label:'Estoque',icon:'▥',permission:'ESTOQUE'},
    {id:'pdv',label:'Frente de caixa',icon:'▱',permission:'CAIXA'},
    {id:'caixa',label:'Sessão de caixa',icon:'▣',permission:'CAIXA'},
    {id:'pos-venda',label:'Pós-venda',icon:'↺',permission:'PEDIDOS'},
    {id:'conteudo',label:'Conteúdo',icon:'◇',permission:'CATALOGO'},
    {id:'auditoria',label:'Auditoria',icon:'◷'}
  ];
  readonly accessible = computed(()=>this.navigation.filter(t=>!t.permission || this.user()?.permissoes.includes(t.permission)));
  readonly visibleProducts = computed(()=>this.products().filter(p=>searchKey(p.nome+' '+p.variacoes.map(v=>v.sku).join(' ')).includes(searchKey(this.search()))));
  readonly stock = computed(()=>this.visibleProducts().flatMap(product=>product.variacoes.map(variant=>({product,variant}))));
  readonly posMatches = computed(()=>this.posProducts().flatMap(product=>product.variacoes.filter(v=>v.ativo).map(variant=>({product,variant})))
    .filter(({product,variant})=>searchKey([product.nome,variant.sku,variant.codigoBarras].join(' ')).includes(searchKey(this.posTerm()))).slice(0,30));
  readonly attrGroups = computed(()=>[...new Map(this.refs().atributos.map(value=>[value.atributoId,value.nome])).entries()]);
  readonly saleSubtotal = computed(()=>this.cart().reduce((sum,row)=>sum+Math.round(row.preco*100)*row.quantidade,0)/100);

  auth = { email:'',senha:'' };
  range = 30;
  channel = 'TODOS';
  tracking = '';
  productForm = cleanProduct();
  variantForm = cleanVariant();
  stockForm = { quantidade:0,motivo:'',custoEntrada:null as number|null };
  banner: Banner = { titulo:'',imagem:'',ativo:false };
  categoryForm = { nome:'',slug:'',paiId:null as number|null };
  supplierForm = { nome:'',email:'' };
  openAmount = 0;
  movement = { tipo:'SUPRIMENTO',valor:0,motivo:'' };
  closeForm = { dinheiro:0,pix:0,credito:0,debito:0,motivo:'' };
  payments = emptyPayments();
  discount = 0;
  requestReason = '';
  restock = 0;
  private saleKey = '';
  currency = currency;
  status = status;

  constructor() {
    window.addEventListener('online',()=>this.online.set(true));
    window.addEventListener('offline',()=>this.online.set(false));
    if (this.api.session()) void this.run(async()=>{
      this.user.set(await this.api.get<User>('/auth/eu'));
      await this.load();
    });
  }

  async login() {
    await this.run(async()=>{
      const result = await this.api.post<Session>('/auth/gestao',this.auth);
      this.auth.senha = '';
      this.api.save(result);
      this.user.set(result.usuario);
      await this.load();
    });
  }

  async logout() {
    try { await this.api.post('/auth/sair'); } catch { /* Clear the local session on a network error. */ }
    this.api.save(null);
    this.user.set(null);
    this.tab.set('dashboard');
    this.cart.set([]);
    this.receipt.set(null);
  }

  async select(tab: Tab) {
    this.tab.set(tab);
    this.search.set('');
    this.success.set('');
    this.order.set(null);
    this.editProduct.set(undefined);
    this.editVariant.set(null);
    this.editStock.set(null);
    this.selectedRequest.set(null);
    await this.refresh();
  }

  async refresh() { await this.run(()=>this.load()); }

  private async load() {
    switch (this.tab()) {
      case 'dashboard': this.dashboard.set(await this.api.get<Dashboard>('/gestao/dashboard?dias='+this.range)); break;
      case 'pedidos': this.orders.set(await this.api.get<Order[]>('/gestao/pedidos')); break;
      case 'catalogo':
        this.refs.set(await this.api.get<References>('/gestao/referencias'));
        this.products.set(await this.api.get<Product[]>('/gestao/produtos'));
        break;
      case 'estoque': this.products.set(await this.api.get<Product[]>('/gestao/estoque')); break;
      case 'pdv':
        this.register.set(await this.api.get<RegisterSession>('/gestao/caixa'));
        this.posProducts.set(await this.api.get<Product[]>('/gestao/pdv/catalogo'));
        break;
      case 'caixa': this.setRegister(await this.api.get<RegisterSession>('/gestao/caixa')); break;
      case 'pos-venda': this.afterSales.set(await this.api.get<AfterSale[]>('/gestao/pos-venda')); break;
      case 'conteudo': this.banner = await this.api.get<Banner>('/catalogo/banner'); break;
      case 'auditoria': this.audit.set(await this.api.get<Audit[]>('/gestao/auditoria')); break;
    }
  }

  async download() {
    await this.run(async()=>{
      const blob = await this.api.download('/gestao/vendas.csv?dias='+this.range+'&canal='+this.channel);
      const link = document.createElement('a');
      link.href = URL.createObjectURL(blob);
      link.download = 'vendas-vira-rua.csv';
      link.click();
      setTimeout(()=>URL.revokeObjectURL(link.href),1000);
    });
  }

  nextStatus(order: Order) {
    return ({AGUARDANDO_ACEITE:'ACEITO',ACEITO:'EM_PREPARO',EM_PREPARO:'A_CAMINHO',A_CAMINHO:'ENTREGUE'} as Record<string,string>)[order.status];
  }

  async openOrder(id: number) {
    this.tracking = '';
    await this.run(async()=>this.order.set(await this.api.get<Order>('/gestao/pedidos/'+id)));
  }

  async advance(order: Order) {
    await this.run(async()=>{
      this.order.set(await this.api.post<Order>('/gestao/pedidos/'+order.id+'/status',{status:this.nextStatus(order),rastreio:this.tracking || null}));
      await this.load();
      this.success.set('Pedido atualizado.');
    });
  }

  delivery(order: Order): string {
    if (!order.endereco) return '';
    try {
      const a = JSON.parse(order.endereco);
      return [a.destinatario,[a.logradouro,a.numero,a.complemento].filter(Boolean).join(', '),[a.bairro,a.cidade,a.uf,a.cep].filter(Boolean).join(' · ')].join(' — ');
    } catch { return ''; }
  }

  product(product?: Product) {
    this.editVariant.set(null);
    this.editProduct.set(product?.id ?? null);
    this.productForm = product ? {
      nome:product.nome,slug:product.slug,descricao:product.descricao,marcaId:product.marcaId ?? null,
      fornecedorId:product.fornecedorId ?? null,precoBase:product.precoBase ?? null,ativo:product.ativo,destaque:product.destaque,
      categorias:product.categorias.map(c=>c.id),colecoes:product.colecoes.map(c=>c.id),imagens:product.imagens.join('\n')
    } : cleanProduct();
  }

  productSlug(value: string) {
    this.productForm.nome=value;
    if (this.editProduct()===null) this.productForm.slug=searchKey(value).replace(/[^a-z0-9]+/g,'-').replace(/^-|-$/g,'');
  }

  async saveProduct() {
    await this.run(async()=>{
      const id = this.editProduct();
      const payload = {...this.productForm,imagens:this.productForm.imagens.split(/\r?\n/).map(s=>s.trim()).filter(Boolean)};
      if (id) await this.api.put('/gestao/produtos/'+id,payload);
      else {
        const result = await this.api.post<{id:number}>('/gestao/produtos',payload);
        this.editVariant.set({product:result.id,variant:null});
        this.variantForm=cleanVariant();
      }
      this.editProduct.set(undefined);
      await this.load();
      this.success.set(id?'Produto atualizado.':'Produto criado. Cadastre a primeira variação e publique quando estiver pronto.');
    });
  }

  variant(product: Product, variant?: Variant) {
    this.editProduct.set(undefined);
    this.editVariant.set({product:product.id,variant:variant?.id ?? null});
    this.variantForm = variant ? {
      sku:variant.sku,codigoBarras:variant.codigoBarras ?? '',preco:variant.precoProprio ?? null,ativo:variant.ativo,
      valores:Object.fromEntries(variant.atributos.map(a=>[a.atributoId,a.id])),limiteBaixo:variant.limiteBaixo ?? 3
    } : cleanVariant();
  }

  async saveVariant() {
    const current = this.editVariant();
    if (!current) return;
    await this.run(async()=>{
      const payload = {...this.variantForm,valores:Object.values(this.variantForm.valores).filter(value=>value!==null)};
      const path = '/gestao/produtos/'+current.product+'/variacoes';
      if (current.variant) await this.api.put(path+'/'+current.variant,payload);
      else await this.api.post(path,payload);
      this.editVariant.set(null);
      await this.load();
      this.success.set('Variação salva.');
    });
  }

  async saveCategory() {
    await this.run(async()=>{
      await this.api.post('/gestao/categorias',this.categoryForm);
      this.categoryForm={nome:'',slug:'',paiId:null};
      await this.load();
      this.success.set('Categoria criada.');
    });
  }

  async saveSupplier() {
    await this.run(async()=>{
      await this.api.post('/gestao/fornecedores',{ ...this.supplierForm,email:this.supplierForm.email || null });
      this.supplierForm={nome:'',email:''};
      await this.load();
      this.success.set('Fornecedor cadastrado.');
    });
  }

  async inspectStock(row: StockRow) {
    this.editStock.set(row);
    this.stockForm={quantidade:0,motivo:'',custoEntrada:null};
    await this.run(async()=>this.stockLog.set(await this.api.get<StockLog[]>('/gestao/estoque/'+row.variant.id+'/movimentos')));
  }

  async adjustStock() {
    const row = this.editStock();
    if (!row) return;
    await this.run(async()=>{
      await this.api.post('/gestao/estoque/'+row.variant.id,this.stockForm);
      this.editStock.set(null);
      await this.load();
      this.success.set('Estoque ajustado.');
    });
  }

  addPos(row: StockRow) {
    const v=row.variant;
    if (!this.register()?.aberto || v.disponivel<1) return;
    const current=this.cart().find(item=>item.variacaoId===v.id);
    if (current) this.countPos(v.id,1);
    else this.cart.update(lines=>[...lines,{variacaoId:v.id,quantidade:1,nome:row.product.nome,sku:v.sku,preco:v.preco,disponivel:v.disponivel}]);
    this.saleKey='';
  }

  countPos(id: number,change: number) {
    this.cart.update(lines=>lines.flatMap(item=>{
      if (item.variacaoId!==id) return [item];
      const qty=item.quantidade+change;
      return qty<=0 ? [] : [{...item,quantidade:Math.min(qty,item.disponivel,99)}];
    }));
    this.saleKey='';
  }

  scan() {
    if (!this.posTerm().trim()) return;
    const search=searchKey(this.posTerm());
    const exact=this.posMatches().find(row=>searchKey(row.variant.sku)===search || row.variant.codigoBarras===search);
    const match=exact ?? (this.posMatches().length===1 ? this.posMatches()[0] : undefined);
    if (match?.variant.disponivel) { this.addPos(match); this.posTerm.set(''); }
  }

  total() { return Math.max(0,Math.round((this.saleSubtotal()-(this.discount || 0))*100)/100); }
  paid() { return Math.round(METHODS.reduce((s,m)=>s+(this.payments[m] || 0),0)*100)/100; }
  change() { return Math.max(0,this.paid()-this.total()); }
  resetKey() { this.saleKey=''; }

  async sell() {
    await this.run(async()=>{
      this.saleKey ||= crypto.randomUUID();
      const items=this.cart().map(({variacaoId,quantidade})=>({variacaoId,quantidade}));
      const pagamentos=METHODS.filter(m=>this.payments[m]>0).map(m=>({metodo:m,valor:this.payments[m]}));
      const order=await this.api.post<Order>('/gestao/pdv/vendas',{itens:items,pagamentos,desconto:this.discount || 0,chave:this.saleKey});
      this.receipt.set(order);
      this.cart.set([]);
      this.payments=emptyPayments();
      this.discount=0;
      this.saleKey='';
      await this.load();
      this.success.set('Venda concluída.');
    });
  }

  print() { window.print(); }

  private setRegister(session: RegisterSession) {
    this.register.set(session);
    const e=session.esperado;
    this.closeForm={dinheiro:e?.DINHEIRO ?? 0,pix:e?.PIX ?? 0,credito:e?.CREDITO ?? 0,debito:e?.DEBITO ?? 0,motivo:''};
  }

  async openRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/abrir',{saldoInicial:this.openAmount}));
      this.success.set('Caixa aberto.');
    });
  }

  async changeRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/movimento',this.movement));
      this.movement={tipo:'SUPRIMENTO',valor:0,motivo:''};
      this.success.set('Movimento registrado.');
    });
  }

  async closeRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/fechar',{...this.closeForm,motivo:this.closeForm.motivo || null}));
      this.success.set('Caixa fechado.');
    });
  }

  review(request: AfterSale) {
    this.selectedRequest.set(request.id);
    this.requestReason='';
    this.restock=request.quantidade ?? 0;
  }

  async decide(request: AfterSale,action: string) {
    await this.run(async()=>{
      await this.api.post('/gestao/pos-venda/'+request.id,{acao:action,motivo:this.requestReason || null,
        unidadesVendaveis:action==='CONFERIR'?this.restock:null});
      this.selectedRequest.set(null);
      await this.load();
      this.success.set('Solicitação atualizada.');
    });
  }

  async saveBanner() {
    await this.run(async()=>{
      await this.api.put('/gestao/banner',this.banner);
      this.success.set('Banner atualizado.');
    });
  }

  attrs(v: Variant) { return v.atributos.map(a=>a.valor).join(' / ') || 'Padrão'; }
  date(value: string) {
    const normalized=value.includes('T')?value:value.replace(' ','T');
    return new Date(/Z|[+-]\d\d:\d\d$/.test(normalized)?normalized:normalized+'Z').toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'});
  }
  caption() { return this.navigation.find(item=>item.id===this.tab())?.label; }

  private async run(action: ()=>Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    try { await action(); }
    catch (error) {
      if (error && typeof error==='object' && 'status' in error && error.status===401 && this.user()) {
        this.api.save(null);
        this.user.set(null);
      }
      this.error.set(message(error));
    } finally { this.busy.set(false); }
  }
}
