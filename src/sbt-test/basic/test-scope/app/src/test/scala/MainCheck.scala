import org.slf4j.LoggerFactory

object MainCheck {
  val logger = LoggerFactory.getLogger("app")
  val values = Main.values.toList :+ Core.name
}
