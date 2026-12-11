package goods.pocket.app.data.local

// Retain the original cause across dispatcher/Flow boundaries; repositories choose the domain operation.
internal class LocalStorageFailure(val failure: Throwable) : RuntimeException(failure)
