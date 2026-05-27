import { useState } from 'react';
import { history, useNavigate } from 'umi';
import { Form, Input, Button, Card, Typography, message } from 'antd';
import { UserOutlined, LockOutlined, RocketOutlined } from '@ant-design/icons';
import { register } from '@/services/auth';

const { Title, Text } = Typography;

/**
 * 注册页面。
 *
 * 与登录页同一视觉语言：白紫渐变背景 + 玻璃质感卡片。
 * 注册成功后自动登录并跳转发布台。
 */
export default function RegisterPage() {
  const [loading, setLoading] = useState(false);
  const navigate = useNavigate();

  const onFinish = async (values: {
    username: string;
    nickname: string;
    password: string;
  }) => {
    setLoading(true);
    try {
      await register({
        username: values.username,
        password: values.password,
        nickname: values.nickname || undefined,
      });
      message.success('注册成功，欢迎加入 SeiBox');
      navigate('/release-studio', { replace: true });
    } catch (err: any) {
      message.error(err.message || '注册失败');
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="login-bg">
      <Card className="login-card" bordered={false}>
        <div className="login-header">
          <RocketOutlined className="login-logo" />
          <Title level={3} style={{ marginBottom: 4 }}>
            注册 SeiBox 账号
          </Title>
          <Text type="secondary">创建账号后即可上传和管理游戏</Text>
        </div>

        <Form
          name="register"
          size="large"
          onFinish={onFinish}
          autoComplete="off"
        >
          <Form.Item
            name="username"
            rules={[
              { required: true, message: '请输入用户名' },
              { min: 3, message: '用户名至少 3 个字符' },
            ]}
          >
            <Input
              prefix={<UserOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="用户名"
              autoFocus
            />
          </Form.Item>

          <Form.Item name="nickname">
            <Input
              prefix={<RocketOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="昵称（选填，默认同用户名）"
            />
          </Form.Item>

          <Form.Item
            name="password"
            rules={[
              { required: true, message: '请输入密码' },
              { min: 6, message: '密码至少 6 位' },
            ]}
          >
            <Input.Password
              prefix={<LockOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="密码"
            />
          </Form.Item>

          <Form.Item
            name="confirm"
            dependencies={['password']}
            rules={[
              { required: true, message: '请确认密码' },
              ({ getFieldValue }) => ({
                validator(_, value) {
                  if (!value || getFieldValue('password') === value) {
                    return Promise.resolve();
                  }
                  return Promise.reject(new Error('两次输入的密码不一致'));
                },
              }),
            ]}
          >
            <Input.Password
              prefix={<LockOutlined style={{ color: '#bfbfbf' }} />}
              placeholder="确认密码"
            />
          </Form.Item>

          <Form.Item style={{ marginBottom: 12 }}>
            <Button
              type="primary"
              htmlType="submit"
              loading={loading}
              block
              style={{ height: 44, fontSize: 15 }}
            >
              注 册
            </Button>
          </Form.Item>
        </Form>

        <div className="login-footer">
          <Text style={{ fontSize: 12, color: '#bbb' }}>
            已有账号？{' '}
            <a onClick={() => navigate('/login')}>
              去登录
            </a>
          </Text>
        </div>
      </Card>
    </div>
  );
}
