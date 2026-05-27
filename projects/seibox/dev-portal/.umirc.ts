import { defineConfig } from 'umi';

export default defineConfig({
  base: '/developer/',
  publicPath: '/developer/',
  npmClient: 'pnpm',
  title: 'SeiBox 开发者门户',
  favicons: ['/developer/favicon.ico'],
  routes: [
    {
      path: '/login',
      component: './Login',
      name: '登录',
      hideInMenu: true,
      layout: false,
    },
    {
      path: '/register',
      component: './Register',
      name: '注册',
      hideInMenu: true,
      layout: false,
    },
    { path: '/', redirect: '/release-studio' },
    {
      path: '/release-studio',
      component: './ReleaseStudio',
      name: '智能上传发布台',
      icon: 'cloud-upload',
    },
    {
      path: '/games',
      component: './MyGames',
      name: '我的游戏',
      icon: 'appstore',
    },
    {
      path: '/games/:gameId/versions',
      component: './GameVersion/List',
      name: '版本列表',
      hideInMenu: true,
    },
    {
      path: '/review-queue',
      component: './ReviewQueue',
      name: '审核队列',
      icon: 'safety',
    },
    {
      path: '/dashboard',
      component: './Dashboard',
      name: '工作台',
      icon: 'dashboard',
    },
    {
      path: '/profile',
      component: './Profile',
      name: '我的',
      icon: 'user',
    },
  ],
  proxy: {
    '/api': {
      target: 'http://localhost:8081',
      changeOrigin: true,
    },
  },
});
