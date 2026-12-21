const [major, minor] = process.versions.node.split('.').map(Number)

if (major < 22 || (major === 22 && minor < 12)) {
  console.error('管理台需要 Node.js 22.12 或更高版本，当前为 ' + process.versions.node + '。')
  console.error('请使用仓库根目录 .nvmrc 指定的版本，例如执行 nvm use，或安装 Node.js 22 LTS 后重试。')
  process.exit(1)
}
