import { useEffect } from 'react';
import { Form, Input, Select, Switch } from 'antd';
import type { GameSummary } from '../../services/api';

interface PublishFormValues {
  gameId?: number;
  changelog: string;
  forceUpdate: boolean;
}

interface PublishFormProps {
  initialVersion?: string;
  games: GameSummary[];
  selectedGameId?: number;
  onChange?: (values: PublishFormValues) => void;
}

/**
 * 发布信息表单。
 * 只让开发者补充系统无法自动识别的业务字段。
 */
export default function PublishForm({
  initialVersion,
  games,
  selectedGameId,
  onChange,
}: PublishFormProps) {
  const [form] = Form.useForm<PublishFormValues>();

  useEffect(() => {
    form.setFieldsValue({
      gameId: selectedGameId,
    });
  }, [form, selectedGameId]);

  return (
    <Form
      form={form}
      layout="vertical"
      onValuesChange={(_, values) => onChange?.(values as PublishFormValues)}
      initialValues={{
        gameId: selectedGameId,
        changelog: '',
        forceUpdate: false,
      }}
    >
      <Form.Item
        name="gameId"
        label="目标游戏"
        extra="发布到哪个游戏由你明确选择，不再猜测默认目标"
        rules={[{ required: true, message: '请选择目标游戏' }]}
      >
        <Select
          placeholder={games.length > 0 ? '请选择目标游戏' : '暂无可发布游戏'}
          options={games.map((game) => ({
            label: game.name,
            value: game.id,
          }))}
          disabled={games.length === 0}
        />
      </Form.Item>

      <Form.Item
        label="版本号"
        extra="版本号来自 manifest 识别结果"
      >
        <Input value={initialVersion} disabled />
      </Form.Item>

      <Form.Item name="changelog" label="更新日志">
        <Input.TextArea
          rows={3}
          placeholder="描述本次更新的内容，如：修复支付回调异常，优化资源加载速度"
        />
      </Form.Item>

      <Form.Item
        name="forceUpdate"
        label="强制更新"
        valuePropName="checked"
      >
        <Switch />
      </Form.Item>
    </Form>
  );
}

export type { PublishFormValues };
