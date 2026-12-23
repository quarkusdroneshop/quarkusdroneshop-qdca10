# quarkusdroneshop-qdca10

Quarkus ベースのドリンク製造マイクロサービス (QDCA10 モデル)。Kafka から注文チケットを受け取り、ドリンク製造のビジネスロジックを実行し、完了イベントを送信します。在庫切れ (86'd) の場合は `eighty-six` トピックにイベントを送信します。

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
