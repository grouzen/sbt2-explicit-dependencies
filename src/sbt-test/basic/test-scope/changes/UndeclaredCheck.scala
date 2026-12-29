import cats.kernel.Eq

object UndeclaredCheck {
  val same = Eq.fromUniversalEquals[String].eqv("a", "a")
}
