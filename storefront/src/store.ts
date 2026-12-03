import { isPlatformBrowser } from '@angular/common';
import { afterNextRender, Component, computed, HostListener, inject, makeStateKey, PendingTasks, PLATFORM_ID, signal, TransferState } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Title } from '@angular/platform-browser';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { Address, AfterSale, Api, Banner, CartItem, CartQuantity, currency, message, Notice, Order, Product, Quote, Reference, References, searchKey, Session, status, User, Variant } from '../../shared/api';

type Panel = 'cart' | 'auth' | 'account' | 'checkout' | 'payment' | 'help' | null;
interface CatalogState { products: Product[]; refs: References; banner: Banner }
const CATALOG = makeStateKey<CatalogState | null>('storefront-catalog-v1');
const GUEST = 'vira-rua-guest-v1';
const CAMPAIGN_IMAGE = '/media/campanha-recorte.png';
const LEGACY_CAMPAIGN_IMAGE = '/media/campanha.jpg';
const blankAddress: Address = { cep: '', logradouro: '', numero: '', complemento: '', bairro: '', cidade: 'São Paulo', uf: 'SP', destinatario: '' };
const demoCategories = [
  { slug: 'camisetas', nome: 'Camisetas', image: '/media/camiseta.jpg', color: '#ff8a58' },
  { slug: 'calcas', nome: 'Calças', image: '/media/cargo.jpg', color: '#ffce50' },
  { slug: 'acessorios', nome: 'Acessórios', image: '/media/bone.jpg', color: '#c5d6fc' },
  { slug: 'calcados', nome: 'Calçados', image: '/media/tenis.jpg', color: '#aebeff' }
];

@Component({
  selector: 'vr-store',
  imports: [FormsModule, RouterLink],
  templateUrl: './store.html'
})
export class Store {
  private readonly api = inject(Api);
  private readonly pending = inject(PendingTasks);
  private readonly transfer = inject(TransferState);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly title = inject(Title);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));
  readonly slug = this.route.snapshot.paramMap.get('slug');
  readonly products = signal<Product[]>([]);
  readonly refs = signal<References>({ categorias: [], marcas: [], colecoes: [], atributos: [] });
  readonly banner = signal<Banner>({ titulo: 'A rua é nossa.', imagem: CAMPAIGN_IMAGE, ativo: true });
  readonly catalogError = signal('');
  readonly loading = signal(true);
  readonly categories = computed(() => {
    const references = this.refs().categorias;
    if (!references.length && (this.loading() || this.catalogError())) {
      return demoCategories.map(item => ({...item, demoImage: true}));
    }
    return references.filter(item => item.paiId == null || item.imagem).map(item => {
      const fallback = demoCategories.find(demo => demo.slug === item.slug);
      return {
        slug: item.slug,
        nome: item.nome,
        image: item.imagem || fallback?.image,
        color: fallback?.color ?? '#c5d6fc',
        demoImage: !item.imagem && Boolean(fallback)
      };
    });
  });
  readonly term = signal('');
  readonly category = signal('');
  readonly brand = signal('');
  readonly collection = signal('');
  readonly color = signal('');
  readonly size = signal('');
  readonly available = signal(false);
  readonly cart = signal<CartItem[]>([]);
  readonly user = signal<User | null>(null);
  readonly panel = signal<Panel>(null);
  readonly orders = signal<Order[]>([]);
  readonly requests = signal<AfterSale[]>([]);
  readonly notices = signal<Notice[]>([]);
  readonly busy = signal(false);
  readonly alert = signal('');
  readonly feedback = signal('');
  readonly selectedVariant = signal<number | null>(null);
  readonly photo = signal(0);
  readonly quote = signal<Quote | null>(null);
  readonly currentOrder = signal<Order | null>(null);
  readonly tab = signal<'orders' | 'requests' | 'notices'>('orders');
  readonly authMode = signal<'login' | 'cadastro'>('login');
  readonly returnForm = signal<number | null>(null);
  readonly detail = computed(() => this.products().find(p => p.slug === this.slug));
  readonly variant = computed(() => this.detail()?.variacoes.find(v => v.id === this.selectedVariant()));
  readonly totalQty = computed(() => this.cart().reduce((sum,item) => sum + item.quantidade,0));
  readonly subtotal = computed(() => this.cart().reduce((sum,item) => sum + (item.preco ?? 0)*item.quantidade,0));
  readonly invalid = computed(() => this.cart().some(item => item.quantidade > item.disponivel || item.preco == null));
  readonly changed = computed(() => this.cart().some(item => item.preco !== item.ultimoPreco));
  readonly filtered = computed(() => this.products().filter(p => {
    const q = searchKey(this.term());
    if (q && !searchKey([p.nome,p.descricao,p.marca,...p.categorias.map(c => c.nome),...p.variacoes.map(v => v.sku)].join(' ')).includes(q)) return false;
    if (this.category() && !p.categorias.some(c => this.within(c,this.category()))) return false;
    if (this.brand() && String(p.marcaId) !== this.brand()) return false;
    if (this.collection() && !p.colecoes.some(c => c.slug === this.collection())) return false;
    return p.variacoes.some(v => (!this.color() || this.attribute(v,'Cor')===this.color())
      && (!this.size() || this.attribute(v,'Tamanho')===this.size()) && (!this.available() || v.disponivel>0));
  }));

  auth = { nome: '', email: '', telefone: '', senha: '' };
  address: Address = { ...blankAddress };
  coupon = '';
  cpf = '';
  method = 'PIX';
  help = 'entrega';
  reason = '';
  requestItem: number | null = null;
  requestQty = 1;
  private fromCheckout = false;
  private checkoutKey = '';
  private timer: ReturnType<typeof setTimeout> | undefined;
  private opener: HTMLElement | null = null;
  currency = currency;
  status = status;

  constructor() {
    const cached = this.transfer.get(CATALOG,null);
    if (cached) {
      this.acceptCatalog(cached);
      this.transfer.remove(CATALOG);
    } else this.pending.run(()=>this.loadCatalog());
    afterNextRender(() => void this.initSession());
  }

  async loadCatalog() {
    this.loading.set(true);
    this.catalogError.set('');
    try {
      const [products,refs,banner] = await Promise.all([
        this.api.get<Product[]>('/catalogo/produtos'),this.api.get<References>('/catalogo/filtros'),this.api.get<Banner>('/catalogo/banner')
      ]);
      const data = { products,refs,banner };
      this.acceptCatalog(data);
      if (!this.browser) this.transfer.set(CATALOG,data);
    } catch (error) {
      this.catalogError.set(message(error));
    } finally {
      this.loading.set(false);
    }
  }

  private acceptCatalog(value: CatalogState) {
    this.products.set(value.products);
    this.refs.set(value.refs);
    this.banner.set(value.banner);
    const detail = this.detail();
    this.selectedVariant.set(detail?.variacoes.length===1 && detail.variacoes[0].disponivel>0 ? detail.variacoes[0].id : null);
    this.title.setTitle(detail ? detail.nome + ' | Vira Rua' : 'Vira Rua — Streetwear em movimento');
    this.loading.set(false);
  }

  private async initSession() {
    const session = this.api.session();
    if (!session) {
      this.cart.set(this.readGuest());
      return;
    }
    try {
      this.user.set(await this.api.get<User>('/auth/eu'));
      this.cart.set(await this.api.get<CartItem[]>('/carrinho'));
    } catch (error) {
      if (error && typeof error==='object' && 'status' in error && error.status===401) this.api.save(null);
      this.user.set(null);
      this.cart.set(this.readGuest());
    }
  }

  private within(category: Reference, slug: string): boolean {
    let current: Reference | undefined = this.refs().categorias.find(c => c.id===category.id) ?? category;
    while (current) {
      if (current.slug===slug) return true;
      const parent: number | undefined = current.paiId;
      current = this.refs().categorias.find(c => c.id===parent);
    }
    return false;
  }

  attribute(v: Variant | CartItem, name: string) { return v.atributos.find(a=>a.nome===name)?.valor ?? ''; }
  variation(v: Variant | CartItem) { return v.atributos.map(a=>a.valor).join(' / ') || 'Padrão'; }
  options(name: string) { return [...new Set(this.refs().atributos.filter(a=>a.nome===name).map(a=>a.valor))]; }
  productImage(product: Product) { return product.imagens[0] ?? ''; }
  promoTitle() { return this.banner().titulo.toLocaleLowerCase('pt-BR') === 'a rua é nossa.'; }
  hasCampaignImage() {
    const image = this.banner().imagem;
    return image === CAMPAIGN_IMAGE || image === LEGACY_CAMPAIGN_IMAGE;
  }
  heroImage() { return this.hasCampaignImage() ? CAMPAIGN_IMAGE : this.banner().imagem; }

  showCatalog(category = '', collection = '') {
    this.category.set(category);
    this.collection.set(collection);
    document.getElementById('catalogo')?.scrollIntoView({ behavior: 'smooth' });
  }

  focusSearch() {
    this.showCatalog();
    document.getElementById('busca')?.focus({ preventScroll: true });
  }

  private readGuest(): CartItem[] {
    if (!this.browser) return [];
    try { return JSON.parse(localStorage.getItem(GUEST) ?? '[]') as CartItem[]; }
    catch { return []; }
  }

  private saveGuest(cart: CartItem[]) {
    try { localStorage.setItem(GUEST,JSON.stringify(cart)); } catch { /* Storage may be restricted. */ }
  }

  private quantities(items: CartItem[]): CartQuantity[] {
    return items.map(({variacaoId,quantidade})=>({ variacaoId,quantidade }));
  }

  private async saveCart(items: CartItem[],confirmPrices = false) {
    const user = this.user();
    if (user) this.cart.set(await this.api.put<CartItem[]>('/carrinho',{ itens: this.quantities(items),confirmarPrecos:confirmPrices }));
    else {
      this.cart.set(items);
      this.saveGuest(items);
    }
  }

  async add(product: Product,variant: Variant) {
    await this.run(async () => {
      const existing = this.cart().find(item=>item.variacaoId===variant.id);
      if ((existing?.quantidade ?? 0) >= Math.min(variant.disponivel,99)) throw { error: { mensagem: 'Você já colocou todas as unidades disponíveis na sacola.' } };
      const lines = this.cart().filter(item=>item.variacaoId!==variant.id);
      lines.push({ variacaoId:variant.id,quantidade:(existing?.quantidade ?? 0)+1,sku:variant.sku,nome:product.nome,
        slug:product.slug,imagem:this.productImage(product),disponivel:variant.disponivel,atributos:variant.atributos,
        preco:variant.preco,ultimoPreco:existing?.ultimoPreco ?? variant.preco });
      await this.saveCart(lines);
      this.flash('Adicionado à sacola.');
    });
    if (this.alert()) this.flash(this.alert());
  }

  async openCart() {
    this.open('cart');
    if (this.user()) await this.run(async()=>this.cart.set(await this.api.get<CartItem[]>('/carrinho')));
    else await this.run(async()=>{
      const products=await this.api.get<Product[]>('/catalogo/produtos');
      const cart=this.cart().map(item=>{
        const current=products.flatMap(product=>product.variacoes).find(variant=>variant.id===item.variacaoId);
        return current ? {...item,preco:current.preco,disponivel:current.disponivel} : {...item,disponivel:0};
      });
      await this.saveCart(cart);
    });
  }

  async quantity(item: CartItem, difference: number) {
    const next = item.quantidade+difference;
    if (next>99 || (difference>0 && next>item.disponivel)) return;
    await this.run(async()=>this.saveCart(this.cart().flatMap(row=>row.variacaoId!==item.variacaoId ? [row] : next<=0 ? [] : [{...row,quantidade:next}])));
  }

  async acknowledge() {
    await this.run(async()=>this.saveCart(this.cart().map(item=>({...item,ultimoPreco:item.preco})),true));
  }

  open(panel: Panel) {
    if (panel && !this.panel() && document.activeElement instanceof HTMLElement) this.opener = document.activeElement;
    this.panel.set(panel);
    this.alert.set('');
    this.returnForm.set(null);
    setTimeout(()=>{
      if (panel && this.panel()===panel) document.querySelector<HTMLElement>('.drawer-head button')?.focus();
      if (!panel && !this.panel()) {
        this.opener?.focus();
        this.opener = null;
      }
    });
  }

  @HostListener('document:keydown.escape')
  close() { if (this.panel()) this.open(null); }

  @HostListener('document:keydown',['$event'])
  containFocus(event: Event) {
    if (!(event instanceof KeyboardEvent) || event.key!=='Tab' || !this.panel()) return;
    const targets = Array.from(document.querySelectorAll<HTMLElement>('.drawer :is(button,input,textarea,select,summary,a[href]):not(:disabled)'))
      .filter(element=>element.getClientRects().length>0);
    const first = targets[0];
    const last = targets.at(-1);
    if (event.shiftKey && document.activeElement===first) { event.preventDefault(); last?.focus(); }
    if (!event.shiftKey && document.activeElement===last) { event.preventDefault(); first?.focus(); }
  }

  beginCheckout() {
    this.alert.set('');
    if (!this.user()) {
      this.fromCheckout = true;
      this.open('auth');
      return;
    }
    this.address.destinatario ||= this.user()?.nome ?? '';
    this.quote.set(null);
    this.checkoutKey = '';
    this.open('checkout');
  }

  async openAccount() {
    this.fromCheckout = false;
    if (!this.user()) this.open('auth');
    else {
      this.open('account');
      await this.run(async()=>this.refreshAccount());
    }
  }

  private async refreshAccount() {
    const [orders,requests,notices] = await Promise.all([
      this.api.get<Order[]>('/pedidos'),this.api.get<AfterSale[]>('/pos-venda'),this.api.get<Notice[]>('/notificacoes')
    ]);
    this.orders.set(orders);
    this.requests.set(requests);
    this.notices.set(notices);
  }

  async authenticate() {
    await this.run(async()=>{
      const signUp = this.authMode()==='cadastro';
      const payload = signUp ? this.auth : { email:this.auth.email,senha:this.auth.senha };
      const session = await this.api.post<Session>('/auth/'+this.authMode(),payload);
      this.auth.senha = '';
      this.api.save(session);
      this.user.set(session.usuario);
      const guest = this.readGuest();
      let merged = await this.api.get<CartItem[]>('/carrinho');
      if (guest.length) {
        try {
          merged = await this.api.post<CartItem[]>('/carrinho/mesclar',{
            itens:guest.map(({variacaoId,quantidade,ultimoPreco})=>({variacaoId,quantidade,precoVisto:ultimoPreco}))
          });
          this.saveGuest([]);
          if (guest.some(item=>!merged.some(line=>line.variacaoId===item.variacaoId && line.quantidade>=item.quantidade))) this.flash('A sacola foi ajustada conforme o estoque.');
        } catch (error) { this.flash(message(error)); }
      }
      this.cart.set(merged);
      if (this.fromCheckout && merged.length && !this.invalid() && !this.changed()) this.beginCheckout();
      else if (this.fromCheckout && merged.length) this.open('cart');
      else { this.open('account'); await this.refreshAccount(); }
    });
  }

  async logout() {
    await this.run(async()=>{
      try { await this.api.post('/auth/sair'); }
      finally {
        this.api.save(null);
        this.user.set(null);
        this.cart.set(this.readGuest());
        this.close();
      }
    });
  }

  clearQuote() { this.quote.set(null); this.checkoutKey = ''; }

  async calculate() {
    await this.run(async()=>{
      this.quote.set(await this.api.post<Quote>('/checkout/cotacao',{ endereco:this.address,cupom:this.coupon || null }));
      this.checkoutKey ||= crypto.randomUUID();
    });
  }

  async place() {
    const quote = this.quote();
    if (!quote) return;
    await this.run(async()=>{
      const order = await this.api.post<Order>('/checkout',{ endereco:this.address,cupom:this.coupon || null,
        cpf:this.cpf,metodo:this.method,total:quote.total,chave:this.checkoutKey });
      this.cpf = '';
      this.currentOrder.set(order);
      this.open('payment');
    });
  }

  showPayment(order: Order) { this.currentOrder.set(order); this.open('payment'); }

  async pay(result: string) {
    const order = this.currentOrder();
    if (!order) return;
    await this.run(async()=>{
      this.currentOrder.set(await this.api.post<Order>('/pedidos/'+order.id+'/pagamento-demo',{ resultado:result }));
      this.cart.set(await this.api.get<CartItem[]>('/carrinho'));
      await this.refreshAccount();
    });
  }

  allowCancel(order: Order) { return ['AGUARDANDO_ACEITE','ACEITO','EM_PREPARO'].includes(order.status); }
  prepareRequest(order: Order) {
    this.returnForm.set(order.id);
    this.reason = '';
    this.requestQty = 1;
    this.requestItem = order.itens[0]?.id ?? null;
  }

  async request(order: Order) {
    await this.run(async()=>{
      const cancel = this.allowCancel(order);
      await this.api.post('/pedidos/'+order.id+'/pos-venda',{ tipo:cancel?'CANCELAMENTO':'DEVOLUCAO',motivo:this.reason,
        itemId:cancel?null:this.requestItem,quantidade:cancel?null:this.requestQty });
      await this.refreshAccount();
      this.returnForm.set(null);
      this.tab.set('requests');
    });
  }

  async read(notice: Notice) {
    await this.run(async()=>{
      await this.api.post('/notificacoes/'+notice.id+'/ler');
      this.notices.update(entries=>entries.map(item=>item.id===notice.id ? {...item,lidaEm:new Date().toISOString()} : item));
    });
  }

  info(topic: string) { this.help=topic; this.open('help'); }

  private async run(operation: ()=>Promise<void>) {
    if (this.busy()) return;
    this.busy.set(true);
    this.alert.set('');
    try { await operation(); }
    catch (error) { this.alert.set(message(error)); }
    finally { this.busy.set(false); }
  }

  private flash(value: string) {
    this.feedback.set(value);
    clearTimeout(this.timer);
    this.timer = setTimeout(()=>this.feedback.set(''),3400);
  }
}
