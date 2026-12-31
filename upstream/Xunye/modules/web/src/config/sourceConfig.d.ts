import type { Source } from '@/source'
import rssSourceEditConfig from './rssSourceEditConfig'

type SourceConfigKey = keyof typeof rssSourceEditConfig
type SourceConfigRecord = {
  title: string
  type: string //"array" | "String" | "Boolean"
  array?: string[]
  hint?: string
  required?: boolean
  id: Partial<keyof Source>
}
type SourceConfigValue = { name: string; children: SourceConfigRecord[] }
export type SourceConfig = Partial<Record<SourceConfigKey, SourceConfigValue>>
