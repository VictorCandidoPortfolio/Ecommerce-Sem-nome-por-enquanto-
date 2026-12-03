package br.com.virarua.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.SourceType;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "pedido")
public class Pedido {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 30)
    private String numero;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cliente_id")
    private Cliente cliente;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "funcionario_id")
    private Funcionario funcionario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sessao_caixa_id")
    private SessaoCaixa sessaoCaixa;

    @Column(name = "chave_idempotencia", nullable = false, unique = true, length = 36, columnDefinition = "char(36)")
    private String chaveIdempotencia;

    @Column(nullable = false, length = 10)
    private String canal;

    @Column(nullable = false, length = 20)
    private String modalidade;

    @Column(nullable = false, length = 35)
    private String status;

    @Column(nullable = false, length = 3, columnDefinition = "char(3)")
    private String moeda = "BRL";

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal subtotal;

    @Column(name = "desconto_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal descontoTotal;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal frete;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal total;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cliente_snapshot", columnDefinition = "json")
    private String clienteSnapshot;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "endereco_snapshot", columnDefinition = "json")
    private String enderecoSnapshot;

    @CreationTimestamp(source = SourceType.DB)
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    @Column(name = "reserva_expira_em")
    private LocalDateTime reservaExpiraEm;

    @Column(name = "pago_em")
    private LocalDateTime pagoEm;

    @Column(name = "concluido_em")
    private LocalDateTime concluidoEm;

    public Long getId() {
        return id;
    }

    public String getNumero() {
        return numero;
    }

    public void setNumero(String numero) {
        this.numero = numero;
    }

    public Cliente getCliente() {
        return cliente;
    }

    public void setCliente(Cliente cliente) {
        this.cliente = cliente;
    }

    public Funcionario getFuncionario() {
        return funcionario;
    }

    public void setFuncionario(Funcionario funcionario) {
        this.funcionario = funcionario;
    }

    public SessaoCaixa getSessaoCaixa() {
        return sessaoCaixa;
    }

    public void setSessaoCaixa(SessaoCaixa sessaoCaixa) {
        this.sessaoCaixa = sessaoCaixa;
    }

    public String getChaveIdempotencia() {
        return chaveIdempotencia;
    }

    public void setChaveIdempotencia(String chaveIdempotencia) {
        this.chaveIdempotencia = chaveIdempotencia;
    }

    public String getCanal() {
        return canal;
    }

    public void setCanal(String canal) {
        this.canal = canal;
    }

    public String getModalidade() {
        return modalidade;
    }

    public void setModalidade(String modalidade) {
        this.modalidade = modalidade;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getMoeda() {
        return moeda;
    }

    public void setMoeda(String moeda) {
        this.moeda = moeda;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(BigDecimal subtotal) {
        this.subtotal = subtotal;
    }

    public BigDecimal getDescontoTotal() {
        return descontoTotal;
    }

    public void setDescontoTotal(BigDecimal descontoTotal) {
        this.descontoTotal = descontoTotal;
    }

    public BigDecimal getFrete() {
        return frete;
    }

    public void setFrete(BigDecimal frete) {
        this.frete = frete;
    }

    public BigDecimal getTotal() {
        return total;
    }

    public void setTotal(BigDecimal total) {
        this.total = total;
    }

    public String getClienteSnapshot() {
        return clienteSnapshot;
    }

    public void setClienteSnapshot(String clienteSnapshot) {
        this.clienteSnapshot = clienteSnapshot;
    }

    public String getEnderecoSnapshot() {
        return enderecoSnapshot;
    }

    public void setEnderecoSnapshot(String enderecoSnapshot) {
        this.enderecoSnapshot = enderecoSnapshot;
    }

    public LocalDateTime getCriadoEm() {
        return criadoEm;
    }

    public LocalDateTime getReservaExpiraEm() {
        return reservaExpiraEm;
    }

    public void setReservaExpiraEm(LocalDateTime reservaExpiraEm) {
        this.reservaExpiraEm = reservaExpiraEm;
    }

    public LocalDateTime getPagoEm() {
        return pagoEm;
    }

    public void setPagoEm(LocalDateTime pagoEm) {
        this.pagoEm = pagoEm;
    }

    public LocalDateTime getConcluidoEm() {
        return concluidoEm;
    }

    public void setConcluidoEm(LocalDateTime concluidoEm) {
        this.concluidoEm = concluidoEm;
    }
}
