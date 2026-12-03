import { copyFile, mkdir, readdir, stat } from 'node:fs/promises'
import { join } from 'node:path'
import { fileURLToPath } from 'node:url'

const source = fileURLToPath(new URL('../frontend/ec-web/src/assets/products/', import.meta.url))
const media = fileURLToPath(new URL('../db/media/', import.meta.url))
const target = fileURLToPath(new URL('../logs/product-media/objects/', import.meta.url))
const models = [
  { category: 1, firstShop: 1, lastShop: 9 },
  { category: 2, firstShop: 10, lastShop: 17 },
  { category: 3, firstShop: 18, lastShop: 25 },
  { category: 4, firstShop: 26, lastShop: 33 },
  { category: 5, firstShop: 34, lastShop: 41 },
  { category: 6, firstShop: 42, lastShop: 50 }
]
const jobs = []

for (const file of await readdir(source)) {
  if (file.endsWith('.webp')) jobs.push({ file: join(source, file), object: join('products', file) })
}

for (const { category, firstShop, lastShop } of models) {
  for (let model = 1; model <= 10; model++) {
    const file = join(media, 'product-models', `${category}-${String(model).padStart(2, '0')}.webp`)
    if (!(await stat(file)).isFile()) throw new Error(`Missing product photo: ${file}`)
    for (let shop = firstShop; shop <= lastShop; shop++) {
      for (const slot of [model * 2 - 1, model * 2]) {
        const object = join('products', `DEMO50-${String(shop).padStart(3, '0')}-${String(slot).padStart(2, '0')}.webp`)
        jobs.push({ file, object })
      }
    }
  }
}

const shopSource = join(media, 'shops')
for (const file of await readdir(shopSource)) {
  if (file.endsWith('.webp')) jobs.push({ file: join(shopSource, file), object: join('shops', file) })
}

await mkdir(join(target, 'products'), { recursive: true })
await mkdir(join(target, 'shops'), { recursive: true })
for (const { file, object } of jobs) await copyFile(file, join(target, object))
console.log(`Staged ${jobs.length} product and shop photos for MinIO at ${target}`)
