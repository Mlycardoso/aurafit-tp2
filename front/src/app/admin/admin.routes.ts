import { Routes } from '@angular/router';

export const adminRoutes: Routes = [
  { path: 'dashboard', loadComponent: () => import('./admin-dashboard').then(m => m.AdminDashboard) },
  { path: 'relatorios', loadComponent: () => import('./admin-relatorios').then(m => m.AdminRelatorios) },
  { path: 'avaliacoes', loadComponent: () => import('./admin-avaliacoes').then(m => m.AdminAvaliacoes) },
  { path: 'pedidos', loadComponent: () => import('./admin-pedidos').then(m => m.AdminPedidos) },
  { path: 'pedidos/:id', loadComponent: () => import('./admin-pedido-detalhe').then(m => m.AdminPedidoDetalhe) },
  { path: 'fretes', loadComponent: () => import('../fretes/frete-tabela').then(m => m.FreteTabela) },
  { path: 'cupons', loadComponent: () => import('../cupons/cupom-lista').then(m => m.CupomLista) },
  { path: 'fornecedores', loadComponent: () => import('../fornecedores/fornecedor-lista').then(m => m.FornecedorLista) },
  { path: 'fornecedores/novo', loadComponent: () => import('../fornecedores/fornecedor-formulario').then(m => m.FornecedorFormulario) },
  { path: 'fornecedores/editar/:id', loadComponent: () => import('../fornecedores/fornecedor-formulario').then(m => m.FornecedorFormulario) },
  {
    path: 'usuarios',
    loadComponent: () => import('../usuarios/usuario-lista').then((m) => m.UsuarioLista),
  },
  {
    path: 'usuarios/novo',
    loadComponent: () => import('../usuarios/usuario-formulario').then((m) => m.UsuarioFormulario),
  },
  {
    path: 'usuarios/editar/:id',
    loadComponent: () => import('../usuarios/usuario-formulario').then((m) => m.UsuarioFormulario),
  },
  {
    path: 'clientes',
    loadComponent: () => import('../clientes/cliente-lista').then((m) => m.ClienteLista),
  },
  {
    path: 'clientes/novo',
    loadComponent: () => import('../clientes/cliente-formulario').then((m) => m.ClienteFormulario),
  },
  {
    path: 'clientes/editar/:id',
    loadComponent: () => import('../clientes/cliente-formulario').then((m) => m.ClienteFormulario),
  },
  {
    path: 'produtos',
    loadComponent: () =>
      import('../produtos/produto-lista/produto-lista').then((m) => m.ProdutoLista),
  },
  {
    path: 'produtos/novo',
    loadComponent: () =>
      import('../produtos/produto-formulario/produto-formulario').then((m) => m.ProdutoFormulario),
  },
  {
    path: 'produtos/editar/:id',
    loadComponent: () =>
      import('../produtos/produto-formulario/produto-formulario').then((m) => m.ProdutoFormulario),
  },
  {
    path: 'marcas',
    loadComponent: () => import('../marcas/marca-lista/marca-lista').then((m) => m.MarcaLista),
  },
  {
    path: 'marcas/novo',
    loadComponent: () =>
      import('../marcas/marca-formulario/marca-formulario').then((m) => m.MarcaFormulario),
  },
  {
    path: 'marcas/editar/:id',
    loadComponent: () =>
      import('../marcas/marca-formulario/marca-formulario').then((m) => m.MarcaFormulario),
  },
  {
    path: 'categorias',
    loadComponent: () =>
      import('../categorias/categoria-lista/categoria-lista').then((m) => m.CategoriaLista),
  },
  {
    path: 'categorias/novo',
    loadComponent: () =>
      import('../categorias/categoria-formulario/categoria-formulario').then(
        (m) => m.CategoriaFormulario,
      ),
  },
  {
    path: 'categorias/editar/:id',
    loadComponent: () =>
      import('../categorias/categoria-formulario/categoria-formulario').then(
        (m) => m.CategoriaFormulario,
      ),
  },
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: '**', redirectTo: 'dashboard' },
];
