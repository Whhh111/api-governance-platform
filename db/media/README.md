# 商城商品与店铺照片

商城运行时从 MinIO 的 `mall-media` 桶读取照片。商品存放在 `products/<SKU>.webp`，店铺存放在 `shops/<店铺编码>.webp`。同类型的演示商品及其规格共用对应的参考照片。演示店铺使用同经营品类的实际店铺场景作为封面。

`product-models` 和 `shops` 包含导入用的照片。`sources.json` 记录照片来源。原有商品照片及来源保存在 [商品种子目录](../../frontend/ec-web/src/assets/products/README.md)，这些文件和新增照片只用于导入。

## 本地导入

在项目根目录设置 `MINIO_ROOT_USER` 和 `MINIO_ROOT_PASSWORD`，再运行以下命令。

```powershell
node scripts/stage-mall-media.mjs
docker compose -p mall-media -f deploy/compose.minio.yml up -d
docker compose -p mall-media -f deploy/compose.minio.yml exec -T minio sh -ec 'mc alias set mall http://127.0.0.1:9000 "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD"; mc mb --ignore-existing mall/mall-media; mc mirror --overwrite /import/objects mall/mall-media; mc anonymous set-json /media-read.json mall/mall-media'
```

导入命令会更新与种子相同的文件名。单独更新一张照片时，可在 MinIO 中按 SKU 或店铺编码更新对应对象。

本地买家端通过 Vite 转发 `/product-media` 和 `/shop-media`，MinIO 管理控制台在 `127.0.0.1:9101`。部署静态前端时，可以将这两个路径分别转发到 MinIO 的 `/mall-media/products` 和 `/mall-media/shops`，也可以在构建时用 `VITE_PRODUCT_IMAGE_BASE` 和 `VITE_SHOP_IMAGE_BASE` 设置对应的公开读取地址。匿名访问仅允许按对象键读取这两个目录下的照片。
