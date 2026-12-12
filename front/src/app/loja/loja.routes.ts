import { Routes } from '@angular/router';
import { authGuard, roleGuard } from '../auth/auth.guards';

export const lojaRoutes: Routes = [
  { path: '', loadComponent: () => import('./loja').then(m => m.Loja) },
  { path: 'produto/:id', loadComponent: () => import('./loja').then(m => m.Loja) },
  { path: 'carrinho', loadComponent: () => import('./loja').then(m => m.Loja) },
  { path: 'favoritos', loadComponent: () => import('./loja').then(m => m.Loja) },
  { path: 'checkout', canActivate: [authGuard, roleGuard], data: { roles: ['CLIENTE'] }, loadComponent: () => import('./loja').then(m => m.Loja) },
  // Paginas fora da vitrine ganham o mesmo cabecalho e rodape da loja.
  {
    path: '',
    loadComponent: () => import('./moldura').then(m => m.MolduraLoja),
    children: [
    { path: 'meus-pedidos/:id', title: 'AuraFit | Pedido', canActivate: [authGuard, roleGuard], data: { roles: ['CLIENTE'] }, loadComponent: () => import('./meu-pedido').then(m => m.MeuPedido) },
    { path: 'meus-pedidos', canActivate: [authGuard, roleGuard], data: { roles: ['CLIENTE'] }, loadComponent: () => import('./meus-pedidos').then(m => m.MeusPedidos) },
    ...(['termos', 'privacidade', 'trocas', 'faq', 'contato'] as const).map((pagina) => ({ path: pagina, data: { pagina }, loadComponent: () => import('./institucional').then(m => m.Institucional) })),
    { path: 'calculadora', loadComponent: () => import('./calculadora').then(m => m.Calculadora) },
    { path: 'comparar', loadComponent: () => import('./comparador').then(m => m.Comparador) },
    { path: 'conta', title: 'AuraFit | Minha conta', canActivate: [authGuard, roleGuard], data: { roles: ['CLIENTE'] }, loadComponent: () => import('./minha-conta').then(m => m.MinhaConta) },
    { path: 'conta-excluida', title: 'AuraFit | Conta excluída', loadComponent: () => import('./conta-excluida').then(m => m.ContaExcluida) },
    ],
  },
  { path: '**', redirectTo: '' },
];
