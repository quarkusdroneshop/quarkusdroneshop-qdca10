# 品質ゲートと ArgoCD によるリリース (qdca10)

品質ゲートを通ったイメージだけを、人の承認なしで、リリースします。通らなかったときは、人が判断して、ArgoCD で Sync します。
仕組みは `quarkusdroneshop-web` と同じです (`quarkusdroneshop-web/argocd/README.md` を参照)。違うのは、candidate の隔離です。

| パス | 内容 |
|---|---|
| `deploy/base/` | 本番扱いの `qdca10` (Deployment・Service・Route)。ArgoCD が管理する |
| `deploy/candidate/` | テスト専用の `qdca10-candidate`。Pipeline が起動し、終わったら消す (ArgoCD の管理外) |
| `argocd/application.yaml` | ArgoCD の Application。自動 Sync は、設定しない |
| `argocd/rbac.yaml` | Pipeline が、Application を更新・Sync できるようにする (web と同じ内容) |

## なぜ candidate を隔離するか

`qdca10` は、本番の Kafka から、注文 (`orders-in`) と在庫数 (`component-stock-quantity`) を読み、結果を `orders-up`、`eighty-six`、`component-stock-decrement` に書きます。
candidate をそのままつなぐと、実際の注文を横取りして、二重に処理し、本番の下流 (`counter`、在庫) に、誤った結果を流します。
そのため、次のように、本番から切り離します。

1. **Kafka を読まない**: `orders-in` と `component-stock-quantity` の受信を、`-D` (システムプロパティ) で無効にする
   (ハイフンを含む名前を、環境変数で渡すと、別の設定として読まれて、起動に失敗します)
2. **書き込み先を分ける**: 3 つの送信先を、使い捨てのトピック (`*-candidate`) に変える。受信を止めているので、通常は、何も書かれません (念のためです)

`qdca10` は、DB を持ちません。

## 導入 (クラスタごとに 1 回。クラスタを変更する作業)

`quarkusdroneshop-web/argocd/README.md` の導入 (OpenShift GitOps、ラベル、`rbac.yaml`) が、済んでいること。そのうえで、

1. `oc apply -f argocd/application.yaml`
2. すでに動いている `qdca10` (`oc new-app` で作ったもの) の引き継ぎ:
   環境変数が、値の直書き (`value`) になっているため、そのままでは、ArgoCD が、ConfigMap から読む形 (`valueFrom`) に、変えられません。
   Deployment `qdca10` を 1 回だけ削除し、すぐに、Application を Sync してください (Service と Route は、そのまま引き継ぎます)。
   `qdca10` が、数十秒、止まります。

## 人が判断して Sync するとき

Application `quarkusdroneshop-qdca10` を、ArgoCD の画面で開き、注釈 `quarkusdroneshop.io/report-url` のレポートを確認してから、Sync します。
