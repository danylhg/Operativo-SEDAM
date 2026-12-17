/**
 * Crea la primera cuenta ADMIN de una instalación vacía (o le da un código nuevo).
 *
 *   node scripts/crear-admin.js <usuario> "<nombre>" "<apellido>"
 *   node scripts/crear-admin.js <usuario> --restablecer
 *
 * No hay contraseña por omisión: se muestra UNA sola vez un código de acceso aleatorio y, al
 * entrar a la web, la persona elige su propia contraseña.
 */
import { pool } from "../db.js";
import { CODIGO_ACCESO_DIAS, ensureCredencialesSchema, prepararCodigoAcceso } from "../utils/credenciales.js";

const args = process.argv.slice(2);
const restablecer = args.includes("--restablecer");
const [username, nombre, apellido] = args.filter((a) => a !== "--restablecer").map((a) => a.trim());

async function main() {
  if (!username || (!restablecer && (!nombre || !apellido))) {
    throw new Error('Uso: node scripts/crear-admin.js <usuario> "<nombre>" "<apellido>"  (o <usuario> --restablecer)');
  }
  await ensureCredencialesSchema();
  const { codigo, password_hash, expira } = await prepararCodigoAcceso();

  if (restablecer) {
    const { rowCount } = await pool.query(
      `UPDATE usuario
          SET password_hash = $2, debe_cambiar_password = TRUE, password_temporal_expira = $3, activo = TRUE
        WHERE LOWER(username) = LOWER($1) AND rol = 'ADMIN'`,
      [username, password_hash, expira]
    );
    if (!rowCount) throw new Error(`No existe el administrador "${username}".`);
  } else {
    const { rows } = await pool.query(
      `SELECT 1 FROM usuario WHERE LOWER(username) = LOWER($1)
       UNION ALL SELECT 1 FROM personal WHERE LOWER(username) = LOWER($1)`,
      [username]
    );
    if (rows.length) throw new Error(`El usuario "${username}" ya existe. Para un código nuevo usa --restablecer.`);
    await pool.query(
      `INSERT INTO usuario (rol, nombre, apellido, username, password_hash, activo,
                            debe_cambiar_password, password_temporal_expira)
       VALUES ('ADMIN', $1, $2, $3, $4, TRUE, TRUE, $5)`,
      [nombre, apellido, username, password_hash, expira]
    );
  }
  console.log(`\nUsuario: ${username}\nCódigo de acceso (vence en ${CODIGO_ACCESO_DIAS} días): ${codigo}\n`);
}

main()
  .catch((err) => {
    console.error("No se pudo preparar el administrador:", err.message);
    process.exitCode = 1;
  })
  .finally(() => pool.end());
