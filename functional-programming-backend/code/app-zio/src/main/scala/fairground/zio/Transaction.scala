package fairground.zio

import java.sql.Connection
import javax.sql.DataSource
import zio.*

/** Runs the work on one connection. Anything but success rolls back. */
def inTransaction[E, A](db: DataSource)(
    work: Connection => IO[E, A]
): IO[E, A] =
  ZIO.scoped {
    ZIO.acquireReleaseExit(connect(db))(commitOrRollback).flatMap(work)
  }

private def connect(db: DataSource): UIO[Connection] =
  ZIO.attemptBlocking {
    val connection = db.getConnection
    connection.setAutoCommit(false)
    connection
  }.orDie

private def commitOrRollback(
    connection: Connection,
    exit: Exit[Any, Any]
): UIO[Unit] =
  ZIO.attemptBlocking {
    try {
      if (exit.isSuccess) connection.commit() else connection.rollback()
    } finally connection.close()
  }.orDie
