const {createProxyMiddleware} = require('http-proxy-middleware');

// 代理服务
module.exports = function (app) {
  app.use(
    createProxyMiddleware("/apiaem", {
      target: "http://localhost:8080", // 代理的后端地址（仓库 backend 目录启动的服务）
      changeOrigin: true,
      pathRewrite: {
        '^/apiaem': ''
      }
    }),
  );
};