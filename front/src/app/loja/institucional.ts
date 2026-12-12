import { Component, computed, effect, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { Meta, Title } from '@angular/platform-browser';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { map } from 'rxjs';
import { ContatoForm } from './contato-form';

export type PaginaInstitucional = 'termos' | 'privacidade' | 'trocas' | 'faq' | 'contato';
interface Secao { titulo: string; paragrafos: string[] }
interface Conteudo { titulo: string; descricao: string; secoes: Secao[] }

/** Textos das paginas institucionais. So descrevem o que a loja faz hoje (nada de prazos ou canais que nao existem). */
export const PAGINAS: Record<PaginaInstitucional, Conteudo> = {
  termos: {
    titulo: 'Termos de uso',
    descricao: 'Condições de uso da loja AuraFit: conta, pedidos, preços, pagamento e entrega de whey protein.',
    secoes: [
      { titulo: 'Sobre a loja', paragrafos: ['A AuraFit é uma loja online dedicada exclusivamente a whey protein. Este site é um projeto acadêmico e o pagamento funciona em modo de teste: nenhuma cobrança real é feita.'] },
      { titulo: 'Conta', paragrafos: ['Para comprar, você cria uma conta com nome, e-mail, telefone e endereço. Você é responsável por manter a senha em sigilo e os dados atualizados em "Minha conta".'] },
      { titulo: 'Pedidos e preços', paragrafos: ['O valor final (produtos, desconto de cupom e frete) é calculado pela loja e mostrado antes do pagamento. Ao criar o pedido, o estoque fica reservado por um tempo limitado; se o pagamento não for confirmado nesse prazo, o pedido expira e os itens voltam ao estoque.', 'Cupons valem somente nas condições cadastradas (validade, valor mínimo e limite de uso).'] },
      { titulo: 'Pagamento', paragrafos: ['Os pagamentos são processados pelo Mercado Pago (Pix, cartão de crédito ou boleto). A AuraFit não recebe nem guarda o número do cartão.'] },
      { titulo: 'Entrega', paragrafos: ['O frete e o prazo dependem do estado (UF) do endereço e do peso dos produtos, nas modalidades Normal e Rápida. O prazo começa a contar a partir da confirmação do pagamento.'] },
    ],
  },
  privacidade: {
    titulo: 'Política de privacidade',
    descricao: 'Como a AuraFit trata seus dados pessoais: cadastro, pedidos, pagamento pelo Mercado Pago e e-mails.',
    secoes: [
      { titulo: 'Dados que coletamos', paragrafos: ['Nome, e-mail, telefone e endereço informados no cadastro, os pedidos feitos e, no boleto, o CPF. Carrinho e favoritos ficam só no seu navegador.'] },
      { titulo: 'Para que usamos', paragrafos: ['Para criar sua conta, calcular o frete, processar e entregar os pedidos e enviar e-mails sobre a conta e os pedidos (boas-vindas, pagamento, envio e recuperação de senha).'] },
      { titulo: 'Compartilhamento com o Mercado Pago', paragrafos: ['Para processar o pagamento, compartilhamos com o Mercado Pago os dados do pagamento (valor e forma escolhida), seu nome e e-mail e, no boleto, também o seu CPF e o seu endereço. Os dados do cartão são digitados em campos do próprio Mercado Pago: a AuraFit recebe só um código (token), a bandeira e os 4 últimos dígitos.', 'O Mercado Pago trata esses dados segundo a política de privacidade dele.'] },
      { titulo: 'Cookies e pagamento', paragrafos: ['A loja salva sua escolha de cookies essenciais ou não essenciais neste navegador. Não adicionamos rastreadores. O SDK do Mercado Pago é essencial para processar pagamentos com cartão e pode ser carregado quando esse meio de pagamento é usado.'] },
      { titulo: 'Senha e segurança', paragrafos: ['A senha é gerenciada pelo serviço de login da loja (Keycloak) e não fica guardada no banco de dados dos pedidos. Os e-mails nunca trazem senha, CPF, endereço completo ou dados de cartão.'] },
      { titulo: 'Seus dados', paragrafos: ['Em Minha conta, você pode consultar e corrigir seus dados, baixar um arquivo JSON com cadastro, pedidos, avaliações e cupons usados, e solicitar a exclusão confirmando a senha atual. Pedidos aguardando pagamento ou envio impedem a exclusão. Quando concluída, a conta é desativada e os dados pessoais dos cadastros e snapshots de entrega são anonimizados; os registros dos pedidos são mantidos.'] },
    ],
  },
  trocas: {
    titulo: 'Trocas e devoluções',
    descricao: 'Direito de arrependimento, produtos com defeito e cancelamento de pedidos na AuraFit.',
    secoes: [
      { titulo: 'Arrependimento', paragrafos: ['Em compras pela internet, você pode desistir em até 7 dias a contar do recebimento (art. 49 do Código de Defesa do Consumidor). O produto deve voltar lacrado, na embalagem original.'] },
      { titulo: 'Produto com defeito ou avariado', paragrafos: ['Se o pote chegar violado, avariado ou diferente do pedido, fale com a loja pela página de contato informando o número do pedido.'] },
      { titulo: 'Cancelamento antes do pagamento', paragrafos: ['Enquanto o pedido aguarda pagamento, você pode cancelá-lo em "Meus pedidos". O estoque e o cupom usados são liberados.'] },
    ],
  },
  faq: {
    titulo: 'Perguntas frequentes',
    descricao: 'Dúvidas sobre whey protein, frete, pagamento por Pix, cartão e boleto, cupons e pedidos na AuraFit.',
    secoes: [
      { titulo: 'Quais formas de pagamento são aceitas?', paragrafos: ['Pix, cartão de crédito (com parcelamento) e boleto, processados pelo Mercado Pago.'] },
      { titulo: 'Como é calculado o frete?', paragrafos: ['Pelo estado (UF) do endereço de entrega e pelo peso total dos produtos. No checkout você escolhe entre entrega Normal e Rápida e vê o valor antes de pagar.'] },
      { titulo: 'Por quanto tempo meu pedido fica reservado?', paragrafos: ['O prazo aparece na tela de pagamento. Se o pagamento não for confirmado até lá, o pedido expira e o estoque é liberado.'] },
      { titulo: 'Como uso um cupom?', paragrafos: ['Digite o código no checkout, antes de ir para o pagamento. O desconto vale nas condições do cupom.'] },
      { titulo: 'O que é o Raio-X do whey?', paragrafos: ['Na página de cada produto mostramos a proteína por dose, a porcentagem de proteína e o preço por grama de proteína, calculados a partir da tabela nutricional do rótulo.'] },
      { titulo: 'Como acompanho meu pedido?', paragrafos: ['Em "Meus pedidos", com a conta em que a compra foi feita. Você também recebe e-mails quando o pagamento é aprovado e quando o pedido é enviado.'] },
    ],
  },
  contato: {
    titulo: 'Contato',
    descricao: 'Fale com a AuraFit sobre pedidos, trocas e dados pessoais pelo formulário de contato.',
    secoes: [
      { titulo: 'Fale com a gente', paragrafos: ['Envie sua mensagem pelo formulário abaixo e responderemos no e-mail informado. Para acompanhar uma compra, use "Meus pedidos"; para corrigir seus dados, use "Minha conta".'] },
    ],
  },
};

/** Paginas institucionais da loja (/loja/termos, /privacidade, /trocas, /faq e /contato). */
@Component({
  standalone: true,
  imports: [RouterLink, ContatoForm],
  styleUrl: './institucional.scss',
  template: `
    <main class="institucional">
      <a class="back" routerLink="/loja">← Voltar à loja</a>
      <p class="eyebrow">AURAFIT</p>
      <h1>{{ conteudo().titulo }}</h1>
      <p class="resumo">{{ conteudo().descricao }}</p>
      @for (s of conteudo().secoes; track s.titulo) {
        <section><h2>{{ s.titulo }}</h2>@for (p of s.paragrafos; track $index) { <p>{{ p }}</p> }</section>
      }
      @if (pagina() === 'contato') { <section aria-label="Formulário de contato"><app-contato-form /></section> }
      <nav class="outras" aria-label="Outras páginas de ajuda">
        <a routerLink="/loja/faq">Perguntas frequentes</a><a routerLink="/loja/trocas">Trocas e devoluções</a><a routerLink="/loja/contato">Contato</a><a routerLink="/loja/termos">Termos de uso</a><a routerLink="/loja/privacidade">Privacidade</a>
      </nav>
    </main>`,
})
export class Institucional {
  protected readonly pagina = toSignal(inject(ActivatedRoute).data.pipe(map((d) => d['pagina'] as PaginaInstitucional)), { initialValue: 'faq' as PaginaInstitucional });
  readonly conteudo = computed(() => PAGINAS[this.pagina()] ?? PAGINAS.faq);
  private readonly title = inject(Title);
  private readonly meta = inject(Meta);

  constructor() {
    effect(() => {
      const c = this.conteudo();
      this.title.setTitle(`${c.titulo} | AuraFit`);
      this.meta.updateTag({ name: 'description', content: c.descricao });
    });
  }
}
