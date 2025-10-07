这是我的netty手写网关项目，

分为FILE本地模式和REGISTRY注册中心模式
本地模式：
单机即可，不需多余组件
![图片描述](image/file.png)

注册中心模式：
需要其他组件，目前仅支持etcd
可自行添加策略，默认轮询
实现动态路由配置，心跳
![图片描述](image/registry.png)

