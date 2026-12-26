# quarkusdroneshop-qdca10

QD-A10 シリーズのドローンの製造の受け口です (Quarkus、B サイト)。役割は2つあります。

- **組立 (従来の方式):** 組立の指示を受け、部品を消費して完了を通知します。部品がなければ `eighty-six` に通知します。
- **工場の手前のファサード (生産管理と工場の方式):** 生産管理の製造指示を設備の形式に変えて工場へ渡し、工場の返事を戻します。下の「ファサード」を参照してください。

## アーキテクチャ

```
dataproduct-assembly-dispatch (prod、Counter の依頼を、データプロダクトが仕分けたもの)
qdca10-in (dev のみ)
    │
    ▼
quarkusdroneshop-qdca10
    │
    ├──▶ orders-up        (製造完了通知 → counter / OrderEvents)
    ├──▶ eighty-six       (在庫切れ通知)
    ├──▶ dataproduct-component-stock-decrement (部品の消費)
    └──◀ dataproduct-component-stock-quantity  (部品の在庫数)
```

## Kafka トピック

| チャネル | dev トピック | prod トピック | 方向 |
|---|---|---|---|
| orders-in | `qdca10-in` | `${ORDERS_IN_TOPIC:dataproduct-assembly-dispatch}` | 受信 |
| orders-up | `orders-up` | `orders-up` | 送信 |
| eighty-six | `eighty-six` | `eighty-six` | 送信 |
| component-stock-decrement | `dataproduct-component-stock-decrement` | 同左 | 送信 |
| component-stock-quantity | `dataproduct-component-stock-quantity` | 同左 | 受信 |

## ファサード

`DRONESHOP_FACADE_ENABLED=true` で有効になります。既定は無効です。状態は持ちません。

| 向き | トピック |
|---|---|
| 受信 | `request-work-order` (生産管理から)、`response-factory-job` (工場から)。失敗は `.dlq` に退避 |
| 送信 | `request-factory-job` (工場へ)、`response-work-order` (生産管理へ)、`request-work-order-quarantine` (却下した指示) |

- 担当するのはPro 以外の機種 (知らない機種は `RANGE` で却下)です。
- 変換できない指示は、`response-work-order` に `REJECTED` を返し、隔離用のトピックに残します。
- 同じ指示が2回届いたら2回渡します。1回にまとめるのは工場です。
- スキーマは `src/main/resources/avro/`。アプリは登録しないので、先に Apicurio に登録してください。

## ローカル開発

```shell
git clone https://github.com/quarkusdroneshop/quarkusdroneshop-support.git
cd quarkusdroneshop-support
docker compose up

cd ../quarkusdroneshop-qdca10
./mvnw quarkus:dev
```

## 環境変数 (本番)

| 変数名 | 説明 |
|---|---|
| `KAFKA_BOOTSTRAP_URLS` | Kafka ブローカー URL |

## パッケージング

```shell
# JVM モード
./mvnw package
java -jar target/quarkusdroneshop-qdca10-1.0-SNAPSHOT-runner.jar

# ネイティブビルド
./mvnw package -Pnative -Dquarkus.native.container-build=true
./target/quarkusdroneshop-qdca10-1.0-SNAPSHOT-runner

# Docker 実行
docker run -i --network="host" \
  -e KAFKA_BOOTSTRAP_URLS=localhost:9092 \
  quarkusdroneshop-qdca10/quarkus-shop-QDCA10:latest
```

## 参考

- [Quarkus](https://quarkus.io/)
- [quarkusdroneshop.github.io](https://quarkusdroneshop.github.io)
