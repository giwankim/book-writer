import fairground.app.BankClient
import fairground.app.Tx
import fairground.domain.Payout

suspend fun send(tx: Tx, bank: BankClient, payout: Payout.Approved) =
    tx.either { bank.send(payout) }
